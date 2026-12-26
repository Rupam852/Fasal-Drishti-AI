package com.fasaldrishti.app.data.ml

import android.content.Context
import android.util.Log
import org.json.JSONObject
import kotlin.math.tanh

/**
 * Lightweight on-device inference runtime for the trained PPO Reinforcement Learning
 * model-routing policy (`assets/rl_router_policy.json`).
 *
 * Executes a 3-layer tanh MLP (12 -> 64 -> 64 -> 5) in <0.1 ms with zero external runtime
 * dependencies, dynamically choosing which offline TFLite specialist(s) to run and when
 * to commit offline vs. recommend cloud escalation.
 */
class RlModelRouterPolicy(context: Context) {

    private data class LinearLayer(
        val weights: Array<FloatArray>,
        val bias: FloatArray
    )

    private var layers: List<LinearLayer> = emptyList()
    val isLoaded: Boolean get() = layers.isNotEmpty()

    init {
        loadPolicy(context)
    }

    private fun loadPolicy(context: Context) {
        try {
            val raw = context.assets.open(POLICY_ASSET).bufferedReader().use { it.readText() }
            val root = JSONObject(raw)
            val layersArr = root.getJSONArray("layers")
            val parsed = mutableListOf<LinearLayer>()
            for (i in 0 until layersArr.length()) {
                val obj = layersArr.getJSONObject(i)
                val wArr = obj.getJSONArray("weight")
                val bArr = obj.getJSONArray("bias")
                val weights = Array(wArr.length()) { r ->
                    val row = wArr.getJSONArray(r)
                    FloatArray(row.length()) { c -> row.getDouble(c).toFloat() }
                }
                val bias = FloatArray(bArr.length()) { b -> bArr.getDouble(b).toFloat() }
                parsed.add(LinearLayer(weights, bias))
            }
            layers = parsed
            Log.d(TAG, "Loaded RL Router Policy (${parsed.size} layers) from $POLICY_ASSET")
        } catch (e: Throwable) {
            Log.w(TAG, "RL Router Policy unavailable, falling back to heuristic: ${e.message}")
            layers = emptyList()
        }
    }

    /**
     * Returns the greedy action index (0=RUN_BASE, 1=RUN_RICE, 2=RUN_WHEAT,
     * 3=COMMIT_OFFLINE, 4=ESCALATE_CLOUD), masking out already-executed models.
     */
    fun selectNextAction(
        obs: FloatArray,
        ranBase: Boolean,
        ranRice: Boolean,
        ranWheat: Boolean
    ): Int {
        if (layers.isEmpty() || obs.size != OBS_DIM) return -1

        var x = obs
        for (i in layers.indices) {
            val layer = layers[i]
            val out = FloatArray(layer.bias.size)
            val isHidden = i < layers.lastIndex
            for (r in layer.weights.indices) {
                var sum = layer.bias[r]
                val row = layer.weights[r]
                for (c in row.indices) {
                    sum += row[c] * x[c]
                }
                out[r] = if (isHidden) tanh(sum.toDouble()).toFloat() else sum
            }
            x = out
        }

        // Mask already-executed model actions and prevent committing before any model ran
        val anyRan = ranBase || ranRice || ranWheat
        var bestAction = ACTION_COMMIT_OFFLINE
        var bestLogit = Float.NEGATIVE_INFINITY
        for (a in x.indices) {
            if (a == ACTION_RUN_BASE && ranBase) continue
            if (a == ACTION_RUN_RICE && ranRice) continue
            if (a == ACTION_RUN_WHEAT && ranWheat) continue
            if (a == ACTION_COMMIT_OFFLINE && !anyRan) continue
            if (x[a] > bestLogit) {
                bestLogit = x[a]
                bestAction = a
            }
        }
        return bestAction
    }

    companion object {
        private const val TAG = "RlModelRouterPolicy"
        private const val POLICY_ASSET = "rl_router_policy.json"
        const val OBS_DIM = 12

        const val ACTION_RUN_BASE = 0
        const val ACTION_RUN_RICE = 1
        const val ACTION_RUN_WHEAT = 2
        const val ACTION_COMMIT_OFFLINE = 3
        const val ACTION_ESCALATE_CLOUD = 4
    }
}
