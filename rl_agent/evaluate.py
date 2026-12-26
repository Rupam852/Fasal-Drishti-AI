"""
Evaluation Suite: Compares the trained PPO RL Model-Routing Policy against
Fasal Drishti's legacy Heuristic Arbiter (from TFLiteDiseaseClassifier.kt).
"""

from __future__ import annotations
import json
from pathlib import Path
import numpy as np
import torch

from env import FasalModelRouterEnv
from ppo_agent import ActorCriticPolicy


def run_heuristic_episode(env: FasalModelRouterEnv) -> tuple[float, bool, int, bool]:
    """Mirrors legacy TFLiteDiseaseClassifier.kt routing thresholds."""
    env.step(env.ACTION_RUN_BASE)
    is_rice = env.hint_rice > 0.5
    is_wheat = env.hint_wheat > 0.5
    if is_rice or env.base_conf < 0.60:
        env.step(env.ACTION_RUN_RICE)
    if is_wheat or env.base_conf < 0.60:
        env.step(env.ACTION_RUN_WHEAT)

    _, rew, _, info = env.step(env.ACTION_COMMIT_OFFLINE)
    # Subtract step costs for fair comparison
    total_rew = rew - 0.06 * env.ran_base - 0.10 * (env.ran_rice + env.ran_wheat)
    models = int(env.ran_base + env.ran_rice + env.ran_wheat)
    return total_rew, bool(info.get("correct", False)), models, False


def main() -> None:
    ckpt = Path(__file__).resolve().parent / "artifacts" / "ppo_router.pt"
    policy = ActorCriticPolicy()
    policy.load_state_dict(torch.load(ckpt, map_location="cpu", weights_only=True))
    policy.eval()

    episodes = 2000
    rl_rewards, rl_correct, rl_models, rl_esc = [], 0, [], 0
    he_rewards, he_correct, he_models = [], 0, []

    for i in range(episodes):
        # RL Policy
        env_rl = FasalModelRouterEnv(seed=5000 + i)
        obs = env_rl.reset()
        done = False
        ep_r = 0.0
        info = {}
        while not done:
            act = policy.act_greedy(torch.tensor(obs, dtype=torch.float32).unsqueeze(0))
            obs, r, done, info = env_rl.step(act)
            ep_r += r
        rl_rewards.append(ep_r)
        if info.get("correct", False):
            rl_correct += 1
        if info.get("escalated", False):
            rl_esc += 1
        rl_models.append(int(env_rl.ran_base + env_rl.ran_rice + env_rl.ran_wheat))

        # Legacy Heuristic on identical episode seed
        env_he = FasalModelRouterEnv(seed=5000 + i)
        env_he.reset()
        h_r, h_ok, h_m, _ = run_heuristic_episode(env_he)
        he_rewards.append(h_r)
        if h_ok:
            he_correct += 1
        he_models.append(h_m)

    report = {
        "episodes": episodes,
        "rl_policy": {
            "mean_reward": round(float(np.mean(rl_rewards)), 4),
            "accuracy_pct": round(100.0 * rl_correct / episodes, 2),
            "avg_models_run": round(float(np.mean(rl_models)), 3),
            "cloud_escalation_pct": round(100.0 * rl_esc / episodes, 2),
        },
        "legacy_heuristic": {
            "mean_reward": round(float(np.mean(he_rewards)), 4),
            "accuracy_pct": round(100.0 * he_correct / episodes, 2),
            "avg_models_run": round(float(np.mean(he_models)), 3),
            "cloud_escalation_pct": 0.0,
        },
    }
    print(json.dumps(report, indent=2))
    out = Path(__file__).resolve().parent / "artifacts" / "eval_comparison.json"
    out.write_text(json.dumps(report, indent=2), encoding="utf-8")


if __name__ == "__main__":
    main()
