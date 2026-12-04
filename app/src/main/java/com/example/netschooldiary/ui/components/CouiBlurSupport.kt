package com.example.netschooldiary.ui.components

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.blur.*
import io.github.suqi8.coui.kmp.effect.LocalCOUIMaterialEffectEnabled
import io.github.suqi8.coui.kmp.effect.LocalMaterialBackdrop
import io.github.suqi8.coui.kmp.effect.LocalPopupMaterialBlur
import io.github.suqi8.coui.kmp.effect.MaterialBackdropProvider
import io.github.suqi8.coui.kmp.effect.MaterialBackdropSpec
import io.github.suqi8.coui.kmp.effect.MaterialBlurBlendMode
import io.github.suqi8.coui.kmp.effect.MaterialBlurProvider
import io.github.suqi8.coui.kmp.effect.MaterialBlurSpec

/**
 * Обертка над OPPO ColorOS `coui-blur` с безопасным fallback на Android < 13 (API < 33).
 */
@Stable
class CouiBackdropState internal constructor(
    internal val backdropOrNull: Any? = null,
    val userEnabled: Boolean = true,
) {
    val isBlurSupported: Boolean
        get() = userEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backdropOrNull != null
}

val LocalGlassEffectPreferred = compositionLocalOf { true }
val LocalDiaryBackdropState = compositionLocalOf { CouiBackdropState(null, userEnabled = false) }

@Composable
fun rememberDiaryBackdropState(
    enabled: Boolean = LocalGlassEffectPreferred.current,
): CouiBackdropState {
    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val backdrop = rememberLayerBackdropCompat()
        return remember(backdrop) { CouiBackdropState(backdrop, userEnabled = true) }
    }
    return remember(enabled) { CouiBackdropState(null, userEnabled = false) }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun rememberLayerBackdropCompat(): LayerBackdrop = rememberLayerBackdrop()

fun Modifier.diaryLayerBackdrop(state: CouiBackdropState): Modifier {
    if (!state.isBlurSupported) return this
    val backdrop = state.backdropOrNull as? LayerBackdrop ?: return this
    return this.layerBackdrop(backdrop)
}

@Composable
fun ProvideCouiBlurLocals(
    state: CouiBackdropState,
    isDark: Boolean,
    content: @Composable () -> Unit,
) {
    if (state.isBlurSupported && state.backdropOrNull is LayerBackdrop) {
        val backdrop = state.backdropOrNull
        val backdropProvider = remember(backdrop, isDark) {
            object : MaterialBackdropProvider {
                override fun materialBackdrop(spec: MaterialBackdropSpec, shape: Shape): Modifier {
                    val style = ViewBlurStyle(
                        blurRadiusPx = spec.blurRadiusPx,
                        layer1 = spec.layer1,
                        mode1 = spec.mode1,
                        layer2 = spec.layer2,
                        mode2 = spec.mode2,
                    )
                    return Modifier.couiViewBlur(
                        backdrop = backdrop,
                        style = style,
                        shape = shape,
                        enabled = true,
                    )
                }
            }
        }
        val popupBlurProvider = remember(backdrop, isDark) {
            object : MaterialBlurProvider {
                override fun materialBlur(spec: MaterialBlurSpec, shape: Shape): Modifier {
                    val blendMode = when (spec.blendMode) {
                        MaterialBlurBlendMode.Overlay -> MaterialBlendMode.Overlay
                        MaterialBlurBlendMode.ColorDodge -> MaterialBlendMode.ColorDodge
                        MaterialBlurBlendMode.GlowOverlay -> MaterialBlendMode.GlowOverlay
                        MaterialBlurBlendMode.GlowColorDodge -> MaterialBlendMode.GlowColorDodge
                    }
                    val style = MaterialBlurStyle(
                        blurRadiusPx = spec.blurRadiusPx,
                        mixColor = spec.mixColor,
                        blendColor = spec.blendColor,
                        blendMode = blendMode,
                    )
                    return Modifier.couiMaterialBlur(
                        backdrop = backdrop,
                        style = style,
                        shape = shape,
                        enabled = true,
                    )
                }
            }
        }
        CompositionLocalProvider(
            LocalDiaryBackdropState provides state,
            LocalCOUIMaterialEffectEnabled provides true,
            LocalMaterialBackdrop provides backdropProvider,
            LocalPopupMaterialBlur provides popupBlurProvider,
            content = content,
        )
    } else {
        CompositionLocalProvider(
            LocalDiaryBackdropState provides state,
            LocalCOUIMaterialEffectEnabled provides false,
            content = content,
        )
    }
}

fun Modifier.couiTopProgressiveBlur(
    state: CouiBackdropState,
    blurRadiusPx: Float = 38f,
): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
    val backdrop = state.backdropOrNull as? LayerBackdrop ?: return this
    return try {
        this.drawBackdrop(
            backdrop = backdrop,
            shape = { RectangleShape },
            effects = {
                progressiveBlur(
                    radiusX = blurRadiusPx,
                    radiusY = blurRadiusPx,
                    gradient = TopAppBarGlowDefaults.Gradient,
                )
            },
            progressiveGradient = TopAppBarGlowDefaults.Gradient,
        )
    } catch (_: Throwable) {
        this
    }
}
