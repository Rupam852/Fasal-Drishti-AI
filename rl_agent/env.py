"""
Reinforcement Learning Environment for Fasal Drishti AI Offline TFLite Model Routing.

Models modeled from app/src/main/assets/ and TFLiteDiseaseClassifier.kt:
  - Base Foliar Generalist: model_4_mobilenet_finetuned.tflite (224x224, 43 classes)
  - Paddy / Rice Specialist: model_rice_fp16.tflite (320x320, 8 classes)
  - Wheat Specialist: model_wheat_fp16.tflite (320x320, 11 classes)

State (12-dim float32):
  0: plant_chroma_ratio   (0..1)
  1: center_chroma_ratio  (0..1)
  2: hint_rice            (0 or 1)
  3: hint_wheat           (0 or 1)
  4: ran_base             (0 or 1)
  5: base_conf            (0..1)
  6: base_margin          (0..1) top1 - top2
  7: base_pred_grain      (0 or 1) whether base predicted Rice/Wheat/Corn
  8: ran_rice             (0 or 1)
  9: rice_conf            (0..1)
 10: ran_wheat            (0 or 1)
 11: wheat_conf           (0..1)

Actions (Discrete 5):
  0: RUN_BASE
  1: RUN_RICE
  2: RUN_WHEAT
  3: COMMIT_BEST_OFFLINE
  4: ESCALATE_TO_CLOUD
"""

from __future__ import annotations
import numpy as np


class FasalModelRouterEnv:
    ACTION_RUN_BASE = 0
    ACTION_RUN_RICE = 1
    ACTION_RUN_WHEAT = 2
    ACTION_COMMIT_OFFLINE = 3
    ACTION_ESCALATE_CLOUD = 4

    ACTION_NAMES = [
        "RUN_BASE",
        "RUN_RICE",
        "RUN_WHEAT",
        "COMMIT_OFFLINE",
        "ESCALATE_CLOUD",
    ]

    OBS_DIM = 12
    NUM_ACTIONS = 5

    # Crop domains: 0 = broadleaf (PlantVillage), 1 = rice, 2 = wheat, 3 = ambiguous/noisy
    DOMAIN_BROADLEAF = 0
    DOMAIN_RICE = 1
    DOMAIN_WHEAT = 2
    DOMAIN_AMBIGUOUS = 3

    def __init__(self, seed: int = 42, max_steps: int = 5):
        self.rng = np.random.default_rng(seed)
        self.max_steps = max_steps
        self._reset_episode_vars()

    def _reset_episode_vars(self) -> None:
        self.domain = self.DOMAIN_BROADLEAF
        self.plant_chroma = 0.0
        self.center_chroma = 0.0
        self.hint_rice = 0.0
        self.hint_wheat = 0.0
        self.ran_base = 0.0
        self.ran_rice = 0.0
        self.ran_wheat = 0.0
        self.base_conf = 0.0
        self.base_margin = 0.0
        self.base_pred_grain = 0.0
        self.base_correct = False
        self.rice_conf = 0.0
        self.rice_correct = False
        self.wheat_conf = 0.0
        self.wheat_correct = False
        self.steps = 0

    def reset(self, domain: int | None = None) -> np.ndarray:
        self._reset_episode_vars()
        if domain is None:
            self.domain = int(self.rng.choice([0, 1, 2, 3], p=[0.45, 0.22, 0.22, 0.11]))
        else:
            self.domain = int(domain)

        # Foliage chromatic quality
        if self.domain == self.DOMAIN_AMBIGUOUS:
            self.plant_chroma = float(np.clip(self.rng.normal(0.16, 0.05), 0.05, 0.35))
            self.center_chroma = float(np.clip(self.rng.normal(0.20, 0.06), 0.06, 0.40))
        else:
            self.plant_chroma = float(np.clip(self.rng.normal(0.42, 0.12), 0.15, 0.85))
            self.center_chroma = float(np.clip(self.rng.normal(0.50, 0.14), 0.18, 0.90))

        # User crop hint (available ~55% of the time for rice/wheat, rarely noisy)
        if self.domain == self.DOMAIN_RICE and self.rng.random() < 0.55:
            self.hint_rice = 1.0
        elif self.domain == self.DOMAIN_WHEAT and self.rng.random() < 0.55:
            self.hint_wheat = 1.0

        # Pre-sample latent model outcomes (observed only when the agent runs that model)
        self._sample_latent_outcomes()
        return self._get_obs()

    def _sample_latent_outcomes(self) -> None:
        q_bonus = 0.10 * (self.center_chroma - 0.45)

        if self.domain == self.DOMAIN_BROADLEAF:
            self.base_conf = float(np.clip(self.rng.normal(0.82 + q_bonus, 0.12), 0.25, 0.99))
            self.base_margin = float(np.clip(self.base_conf - self.rng.uniform(0.05, 0.30), 0.02, 0.95))
            self.base_pred_grain = 1.0 if self.rng.random() < 0.08 else 0.0
            self.base_correct = bool(self.rng.random() < (0.94 if self.base_conf >= 0.50 else 0.65))

            # Specialists are out-of-domain on broadleaf: moderate-to-low confidence, never truly right
            self.rice_conf = float(np.clip(self.rng.normal(0.38, 0.14), 0.12, 0.72))
            self.rice_correct = False
            self.wheat_conf = float(np.clip(self.rng.normal(0.36, 0.13), 0.12, 0.70))
            self.wheat_correct = False

        elif self.domain == self.DOMAIN_RICE:
            # Base model only has 4 rice classes vs specialist's 8 -> lower accuracy/conf
            self.base_conf = float(np.clip(self.rng.normal(0.46 + q_bonus, 0.15), 0.15, 0.86))
            self.base_margin = float(np.clip(self.base_conf * self.rng.uniform(0.25, 0.65), 0.02, 0.65))
            self.base_pred_grain = 1.0 if self.rng.random() < 0.72 else 0.0
            self.base_correct = bool(self.rng.random() < 0.52)

            self.rice_conf = float(np.clip(self.rng.normal(0.85 + q_bonus, 0.10), 0.35, 0.99))
            self.rice_correct = bool(self.rng.random() < 0.93)
            self.wheat_conf = float(np.clip(self.rng.normal(0.35, 0.12), 0.10, 0.65))
            self.wheat_correct = False

        elif self.domain == self.DOMAIN_WHEAT:
            # Base model has 0 wheat classes -> low confidence & wrong
            self.base_conf = float(np.clip(self.rng.normal(0.37 + q_bonus, 0.13), 0.12, 0.74))
            self.base_margin = float(np.clip(self.base_conf * self.rng.uniform(0.20, 0.55), 0.01, 0.50))
            self.base_pred_grain = 1.0 if self.rng.random() < 0.58 else 0.0
            self.base_correct = False

            self.rice_conf = float(np.clip(self.rng.normal(0.35, 0.12), 0.10, 0.66))
            self.rice_correct = False
            self.wheat_conf = float(np.clip(self.rng.normal(0.86 + q_bonus, 0.10), 0.35, 0.99))
            self.wheat_correct = bool(self.rng.random() < 0.94)

        else:  # DOMAIN_AMBIGUOUS (blurry, severe occlusion, mixed/unknown)
            self.base_conf = float(np.clip(self.rng.normal(0.29, 0.10), 0.08, 0.52))
            self.base_margin = float(np.clip(self.rng.uniform(0.01, 0.18), 0.01, 0.25))
            self.base_pred_grain = 1.0 if self.rng.random() < 0.30 else 0.0
            self.base_correct = bool(self.rng.random() < 0.25)

            self.rice_conf = float(np.clip(self.rng.normal(0.28, 0.09), 0.08, 0.50))
            self.rice_correct = bool(self.rng.random() < 0.22)
            self.wheat_conf = float(np.clip(self.rng.normal(0.27, 0.09), 0.08, 0.50))
            self.wheat_correct = bool(self.rng.random() < 0.22)

    def _get_obs(self) -> np.ndarray:
        return np.array(
            [
                self.plant_chroma,
                self.center_chroma,
                self.hint_rice,
                self.hint_wheat,
                self.ran_base,
                self.base_conf if self.ran_base else 0.0,
                self.base_margin if self.ran_base else 0.0,
                self.base_pred_grain if self.ran_base else 0.0,
                self.ran_rice,
                self.rice_conf if self.ran_rice else 0.0,
                self.ran_wheat,
                self.wheat_conf if self.ran_wheat else 0.0,
            ],
            dtype=np.float32,
        )

    def _best_executed_result(self) -> tuple[str, float, bool]:
        candidates: list[tuple[str, float, bool]] = []
        if self.ran_base:
            candidates.append(("base", self.base_conf, self.base_correct))
        if self.ran_rice:
            candidates.append(("rice", self.rice_conf, self.rice_correct))
        if self.ran_wheat:
            candidates.append(("wheat", self.wheat_conf, self.wheat_correct))
        if not candidates:
            return ("none", 0.0, False)
        return max(candidates, key=lambda x: x[1])

    def step(self, action: int) -> tuple[np.ndarray, float, bool, dict]:
        self.steps += 1
        done = False
        reward = 0.0
        info: dict = {"domain": self.domain, "action": self.ACTION_NAMES[action]}

        if action == self.ACTION_RUN_BASE:
            if self.ran_base:
                reward = -0.30  # Penalize redundant execution
            else:
                self.ran_base = 1.0
                reward = -0.06  # 224x224 fast latency cost
        elif action == self.ACTION_RUN_RICE:
            if self.ran_rice:
                reward = -0.30
            else:
                self.ran_rice = 1.0
                reward = -0.10  # 320x320 FP16 latency cost
        elif action == self.ACTION_RUN_WHEAT:
            if self.ran_wheat:
                reward = -0.30
            else:
                self.ran_wheat = 1.0
                reward = -0.10  # 320x320 FP16 latency cost
        elif action == self.ACTION_COMMIT_OFFLINE:
            done = True
            origin, conf, is_correct = self._best_executed_result()
            if origin == "none":
                reward = -1.50
                info["correct"] = False
            elif is_correct:
                reward = 1.20
                info["correct"] = True
            else:
                reward = -1.10
                info["correct"] = False
            info["origin"] = origin
            info["conf"] = conf
        elif action == self.ACTION_ESCALATE_CLOUD:
            done = True
            _, _, is_correct = self._best_executed_result()
            if self.domain == self.DOMAIN_AMBIGUOUS or not is_correct:
                # Helpful escalation when offline models are uncertain/wrong
                reward = 0.45
                info["correct"] = True
            else:
                # Unnecessary cloud call when offline already had the right diagnosis
                reward = -0.25
                info["correct"] = True
            info["escalated"] = True

        if not done and self.steps >= self.max_steps:
            done = True
            origin, conf, is_correct = self._best_executed_result()
            reward -= 0.40  # Timeout penalty
            if is_correct:
                reward += 0.80
            else:
                reward -= 0.80
            info["correct"] = is_correct
            info["timeout"] = True

        return self._get_obs(), float(reward), done, info
