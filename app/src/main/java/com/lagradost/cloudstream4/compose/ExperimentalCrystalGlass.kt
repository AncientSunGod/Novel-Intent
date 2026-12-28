package com.lagradost.cloudstream4.compose

/**
 * Single reversible toggle for the experimental Zangetsu / Kototoro / NeoQN
 * crystal-glass UI redesign.
 *
 * Set [ENABLED] to `false` to immediately restore the previous bottom navigation
 * layout, liquid-glass modifier styling, reader frosted bars, and dialog frames.
 */
object ExperimentalCrystalGlass {
    const val ENABLED: Boolean = true
}
