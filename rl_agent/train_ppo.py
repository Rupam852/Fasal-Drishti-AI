"""
PPO Training Script for Fasal Drishti AI Model Routing Agent.
Trains locally using PyTorch, monitors convergence, and exports the best checkpoint
to both rl_agent/artifacts/ and app/src/main/assets/rl_router_policy.json.
"""

from __future__ import annotations
import json
from pathlib import Path
import numpy as np
import torch
import torch.nn as nn
import torch.optim as optim

from env import FasalModelRouterEnv
from ppo_agent import ActorCriticPolicy


def compute_gae(
    rewards: list[float],
    values: list[float],
    dones: list[bool],
    gamma: float = 0.99,
    gae_lambda: float = 0.95,
) -> tuple[np.ndarray, np.ndarray]:
    n = len(rewards)
    advantages = np.zeros(n, dtype=np.float32)
    last_gae = 0.0
    for t in reversed(range(n)):
        next_non_terminal = 0.0 if dones[t] else 1.0
        next_val = 0.0 if t == n - 1 else values[t + 1]
        delta = rewards[t] + gamma * next_val * next_non_terminal - values[t]
        last_gae = delta + gamma * gae_lambda * next_non_terminal * last_gae
        advantages[t] = last_gae
    returns = advantages + np.array(values, dtype=np.float32)
    return advantages, returns


def evaluate_policy(policy: ActorCriticPolicy, episodes: int = 400, seed: int = 999) -> dict:
    eval_env = FasalModelRouterEnv(seed=seed)
    rewards = []
    correct_count = 0
    models_run = []
    escalations = 0

    for _ in range(episodes):
        obs = eval_env.reset()
        done = False
        ep_rew = 0.0
        info = {}
        while not done:
            obs_t = torch.tensor(obs, dtype=torch.float32).unsqueeze(0)
            action = policy.act_greedy(obs_t)
            obs, r, done, info = eval_env.step(action)
            ep_rew += r
        rewards.append(ep_rew)
        if info.get("correct", False):
            correct_count += 1
        if info.get("escalated", False):
            escalations += 1
        models_run.append(int(eval_env.ran_base + eval_env.ran_rice + eval_env.ran_wheat))

    return {
        "mean_reward": float(np.mean(rewards)),
        "accuracy": float(correct_count / episodes),
        "avg_models_run": float(np.mean(models_run)),
        "escalation_rate": float(escalations / episodes),
    }


def train(
    total_updates: int = 120,
    steps_per_update: int = 1024,
    lr: float = 3e-4,
    clip_eps: float = 0.2,
    entropy_coef: float = 0.02,
    epochs: int = 6,
    batch_size: int = 128,
    seed: int = 42,
) -> None:
    torch.manual_seed(seed)
    np.random.seed(seed)

    env = FasalModelRouterEnv(seed=seed)
    policy = ActorCriticPolicy(env.OBS_DIM, env.NUM_ACTIONS, hidden_dim=64)
    optimizer = optim.Adam(policy.parameters(), lr=lr, eps=1e-5)

    best_eval_reward = -1e9
    best_state = None
    history = []

    obs = env.reset()
    for update in range(1, total_updates + 1):
        # Linear entropy annealing for crisp greedy convergence in late updates
        curr_ent_coef = entropy_coef * max(0.15, 1.0 - update / total_updates)

        buf_obs, buf_act, buf_logp, buf_rew, buf_val, buf_done = [], [], [], [], [], []
        for _ in range(steps_per_update):
            obs_t = torch.tensor(obs, dtype=torch.float32).unsqueeze(0)
            with torch.no_grad():
                act, logp, _, val = policy.get_action_and_value(obs_t)

            next_obs, rew, done, _ = env.step(int(act.item()))
            buf_obs.append(obs)
            buf_act.append(int(act.item()))
            buf_logp.append(float(logp.item()))
            buf_rew.append(rew)
            buf_val.append(float(val.item()))
            buf_done.append(done)

            obs = env.reset() if done else next_obs

        adv, ret = compute_gae(buf_rew, buf_val, buf_done)
        adv = (adv - adv.mean()) / (adv.std() + 1e-8)

        t_obs = torch.tensor(np.array(buf_obs), dtype=torch.float32)
        t_act = torch.tensor(np.array(buf_act), dtype=torch.long)
        t_old_logp = torch.tensor(np.array(buf_logp), dtype=torch.float32)
        t_adv = torch.tensor(adv, dtype=torch.float32)
        t_ret = torch.tensor(ret, dtype=torch.float32)

        indices = np.arange(steps_per_update)
        for _ in range(epochs):
            np.random.shuffle(indices)
            for start in range(0, steps_per_update, batch_size):
                mb = indices[start : start + batch_size]
                _, new_logp, entropy, new_val = policy.get_action_and_value(t_obs[mb], t_act[mb])
                ratio = torch.exp(new_logp - t_old_logp[mb])
                surr1 = ratio * t_adv[mb]
                surr2 = torch.clamp(ratio, 1.0 - clip_eps, 1.0 + clip_eps) * t_adv[mb]
                actor_loss = -torch.min(surr1, surr2).mean()
                critic_loss = 0.5 * nn.functional.mse_loss(new_val, t_ret[mb])
                loss = actor_loss + critic_loss - curr_ent_coef * entropy.mean()

                optimizer.zero_grad()
                loss.backward()
                nn.utils.clip_grad_norm_(policy.parameters(), 0.5)
                optimizer.step()

        if update % 15 == 0 or update == total_updates:
            metrics = evaluate_policy(policy, episodes=400, seed=999)
            history.append({"update": update, **metrics})
            print(
                f"[Update {update:3d}/{total_updates}] "
                f"MeanReward={metrics['mean_reward']:+.4f} | "
                f"Acc={metrics['accuracy']*100:.2f}% | "
                f"AvgModels={metrics['avg_models_run']:.2f} | "
                f"Escalate={metrics['escalation_rate']*100:.1f}%"
            )
            if metrics["mean_reward"] > best_eval_reward:
                best_eval_reward = metrics["mean_reward"]
                best_state = {k: v.clone() for k, v in policy.state_dict().items()}

    if best_state is not None:
        policy.load_state_dict(best_state)

    root = Path(__file__).resolve().parent.parent
    artifacts_dir = Path(__file__).resolve().parent / "artifacts"
    artifacts_dir.mkdir(parents=True, exist_ok=True)

    torch.save(policy.state_dict(), artifacts_dir / "ppo_router.pt")
    (artifacts_dir / "training_history.json").write_text(json.dumps(history, indent=2), encoding="utf-8")

    metadata = {
        "best_eval_reward": round(best_eval_reward, 4),
        "trained_updates": total_updates,
        "models": ["model_4_mobilenet_finetuned.tflite", "model_rice_fp16.tflite", "model_wheat_fp16.tflite"],
    }
    policy.export_actor_json(artifacts_dir / "rl_router_policy.json", metadata=metadata)
    policy.export_actor_json(root / "app" / "src" / "main" / "assets" / "rl_router_policy.json", metadata=metadata)
    print(f"Saved best policy (MeanReward={best_eval_reward:+.4f}) to assets/rl_router_policy.json")


if __name__ == "__main__":
    train()
