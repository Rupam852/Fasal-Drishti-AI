"""
Lightweight PyTorch Actor-Critic (PPO) Policy Network for Fasal Drishti Model Routing.
Designed with compact MLP dimensions (12 -> 64 -> 64 -> 5) so the exported JSON weights
can execute in <0.1 ms natively on Android Kotlin without requiring PyTorch Mobile.
"""

from __future__ import annotations
import json
from pathlib import Path
import torch
import torch.nn as nn
from torch.distributions import Categorical


class ActorCriticPolicy(nn.Module):
    def __init__(self, obs_dim: int = 12, num_actions: int = 5, hidden_dim: int = 64):
        super().__init__()
        self.actor = nn.Sequential(
            nn.Linear(obs_dim, hidden_dim),
            nn.Tanh(),
            nn.Linear(hidden_dim, hidden_dim),
            nn.Tanh(),
            nn.Linear(hidden_dim, num_actions),
        )
        self.critic = nn.Sequential(
            nn.Linear(obs_dim, hidden_dim),
            nn.Tanh(),
            nn.Linear(hidden_dim, hidden_dim),
            nn.Tanh(),
            nn.Linear(hidden_dim, 1),
        )

    def forward(self, obs: torch.Tensor) -> tuple[torch.Tensor, torch.Tensor]:
        logits = self.actor(obs)
        value = self.critic(obs).squeeze(-1)
        return logits, value

    def get_action_and_value(
        self, obs: torch.Tensor, action: torch.Tensor | None = None
    ) -> tuple[torch.Tensor, torch.Tensor, torch.Tensor, torch.Tensor]:
        logits, value = self.forward(obs)
        dist = Categorical(logits=logits)
        if action is None:
            action = dist.sample()
        return action, dist.log_prob(action), dist.entropy(), value

    def act_greedy(self, obs: torch.Tensor) -> int:
        with torch.no_grad():
            logits, _ = self.forward(obs)
            return int(torch.argmax(logits, dim=-1).item())

    def export_actor_json(self, path: Path, metadata: dict | None = None) -> None:
        layers = []
        for mod in self.actor:
            if isinstance(mod, nn.Linear):
                layers.append(
                    {
                        "weight": mod.weight.detach().cpu().numpy().tolist(),
                        "bias": mod.bias.detach().cpu().numpy().tolist(),
                    }
                )
        payload = {
            "version": 1,
            "obs_dim": int(self.actor[0].in_features),
            "num_actions": int(self.actor[-1].out_features),
            "activation": "tanh",
            "layers": layers,
            "metadata": metadata or {},
        }
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(payload, indent=2), encoding="utf-8")
