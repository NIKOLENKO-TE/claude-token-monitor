package com.claudemonitor.statusbar

import java.awt.*
import javax.swing.JPanel
import javax.swing.Timer

internal object LogoRenderer {

    fun drawClaudeLogo(
        g2: Graphics2D,
        cx: Int, cy: Int, r: Float,
        angle: Float, noiseFrame: Int,
        breatheAmp: Float, breatheSpeed: Float,
        glitchFreq: Float, noiseCount: Int,
        particleCount: Int, trailLen: Int, orbitSpeed: Float,
        marbleCount: Int = 0
    ) {
        val TWO_PI    = (2 * Math.PI).toFloat()
        val savedStroke = g2.stroke
        val savedPaint  = g2.paint

        val ct = Math.sin(angle * 0.45).toFloat() * 0.5f + 0.5f
        val rc = (0xE8 + (0xFF - 0xE8) * ct * 0.55f).toInt()
        val gc = (0x70 + (0xA8 - 0x70) * ct).toInt()
        val bc = (0x4A + (0x60 - 0x4A) * ct).toInt()

        val breathe = (1f - breatheAmp) + breatheAmp * Math.sin(angle * breatheSpeed.toDouble()).toFloat()

        val noiseRng = java.util.Random(noiseFrame.toLong() / 6)
        repeat(noiseCount) {
            val dist  = (0.30f + noiseRng.nextFloat() * 0.82f) * r
            val theta = noiseRng.nextFloat() * TWO_PI
            val nx    = (cx + dist * Math.cos(theta.toDouble())).toInt()
            val ny    = (cy + dist * Math.sin(theta.toDouble())).toInt()
            val alpha = (25 + noiseRng.nextFloat() * 165).toInt()
            val sz    = maxOf((noiseRng.nextFloat() * 2f + 0.5f).toInt(), 1)
            g2.color  = if (noiseRng.nextFloat() < glitchFreq)
                Color(255, 210, 170, alpha)
            else
                Color(rc, gc, bc, alpha)
            g2.fillRect(nx, ny, sz, sz)
        }

        for (i in 0 until particleCount) {
            val basePhase = angle * orbitSpeed + i * (TWO_PI / maxOf(particleCount, 1))
            val orbitR    = r * (0.50f + 0.18f * Math.sin(angle * 0.85 + i).toFloat()) * breathe
            for (t in trailLen downTo 0) {
                val trailPhase = basePhase - t * 0.14f
                val px       = cx + orbitR * Math.cos(trailPhase.toDouble()).toFloat()
                val py       = cy + orbitR * Math.sin(trailPhase.toDouble()).toFloat()
                val progress = 1f - t.toFloat() / maxOf(trailLen, 1)
                val pSize    = maxOf(r * 0.14f * progress, 0.5f)
                val fade     = (0.45f + 0.55f * Math.sin(basePhase.toDouble()).toFloat()).coerceIn(0.15f, 1f)
                val alpha    = (230 * progress * progress * fade).toInt().coerceIn(10, 230)
                g2.color     = Color(rc, gc, bc, alpha)
                val d        = maxOf((pSize * 2).toInt(), 1)
                g2.fillOval((px - pSize).toInt(), (py - pSize).toInt(), d, d)
            }
        }

        val coreR = r * 0.32f * breathe
        if (coreR > 1f) {
            val grad = RadialGradientPaint(
                cx.toFloat(), cy.toFloat(), coreR,
                floatArrayOf(0f, 0.55f, 1f),
                arrayOf(Color(rc, gc, bc, 215), Color(rc, gc, bc, 75), Color(rc, gc, bc, 0))
            )
            g2.paint = grad
            g2.fillOval((cx - coreR).toInt(), (cy - coreR).toInt(), (coreR * 2).toInt(), (coreR * 2).toInt())
            g2.paint = savedPaint
        }

        // Glass marble particles
        if (marbleCount > 0) drawMarbles(g2, cx, cy, r, noiseFrame, marbleCount, savedStroke)

        g2.stroke = savedStroke
    }

    private fun drawMarbles(g2: Graphics2D, cx: Int, cy: Int, r: Float, frame: Int, count: Int, savedStroke: java.awt.Stroke) {
        for (i in 0 until count) {
            // Per-marble stable parameters derived from index
            val seed = (i * 0x9E3779B9L) and 0xFFFFFFFFL
            val rng = java.util.Random(seed)

            val freqX  = 0.020f + rng.nextFloat() * 0.018f
            val freqY  = 0.015f + rng.nextFloat() * 0.013f
            val phaseX = rng.nextFloat() * (2f * Math.PI.toFloat())
            val phaseY = rng.nextFloat() * (2f * Math.PI.toFloat())
            val rangeX = r * (0.30f + rng.nextFloat() * 0.40f)
            val rangeY = r * (0.30f + rng.nextFloat() * 0.40f)
            val marbleR = 2f + rng.nextFloat() * 2.2f

            val dx = (rangeX * Math.sin((frame * freqX + phaseX).toDouble())).toFloat()
            val dy = (rangeY * Math.sin((frame * freqY + phaseY).toDouble())).toFloat()

            // Life cycle — fade in / stay / fade out
            val lifePeriod = 160L + (rng.nextFloat() * 130).toLong()
            val lifeOffset = (rng.nextFloat() * lifePeriod).toLong()
            val lifeT      = ((frame + lifeOffset) % lifePeriod).toFloat() / lifePeriod
            val lifeFade   = when {
                lifeT < 0.18f -> lifeT / 0.18f
                lifeT > 0.82f -> (1f - lifeT) / 0.18f
                else          -> 1f
            }.coerceIn(0f, 1f)
            if (lifeFade < 0.01f) continue

            // Sparkle — brief bright flash at irregular intervals
            val sparkPeriod = 90L + (rng.nextFloat() * 110).toLong()
            val sparkOffset = (rng.nextFloat() * sparkPeriod).toLong()
            val sparkT      = ((frame + sparkOffset) % sparkPeriod).toFloat() / sparkPeriod
            val sparkle     = if (sparkT < 0.08f) ((1f - sparkT / 0.08f) * lifeFade).coerceIn(0f, 1f) else 0f

            val px = cx + dx
            val py = cy + dy
            val baseAlpha = (lifeFade * 170f).toInt().coerceIn(0, 255)
            val d = (marbleR * 2).toInt().coerceAtLeast(2)

            // Glass body — blue-white translucent sphere
            g2.color = Color(155, 190, 255, (baseAlpha * 0.55f).toInt())
            g2.fillOval((px - marbleR).toInt(), (py - marbleR).toInt(), d, d)

            // Rim highlight — thin bright edge
            val rimAlpha = (baseAlpha * 0.45f).toInt()
            if (rimAlpha > 5 && marbleR >= 2f) {
                g2.stroke = BasicStroke(marbleR * 0.28f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                g2.color = Color(210, 230, 255, rimAlpha)
                val od = (d - 1).coerceAtLeast(1)
                g2.drawOval((px - marbleR + 0.5f).toInt(), (py - marbleR + 0.5f).toInt(), od, od)
            }

            // Specular highlight — small white dot at top-left
            val hiliteR = (marbleR * 0.35f).coerceAtLeast(0.5f)
            val hiliteAlpha = (lifeFade * 200f).toInt().coerceIn(0, 255)
            g2.color = Color(255, 255, 255, hiliteAlpha)
            val hd = (hiliteR * 2).toInt().coerceAtLeast(1)
            g2.fillOval((px - marbleR * 0.5f - hiliteR).toInt(), (py - marbleR * 0.6f - hiliteR).toInt(), hd, hd)

            // Sparkle flash — full bright white center
            if (sparkle > 0.04f) {
                val sAlpha = (sparkle * 255f).toInt().coerceIn(0, 255)
                g2.color = Color(255, 255, 255, sAlpha)
                val sr = (marbleR * 0.6f).coerceAtLeast(0.5f)
                val sd = (sr * 2).toInt().coerceAtLeast(1)
                g2.fillOval((px - sr).toInt(), (py - sr).toInt(), sd, sd)
                // Cross-shaped glint
                if (sparkle > 0.5f && marbleR >= 2.5f) {
                    g2.stroke = BasicStroke(0.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                    g2.color = Color(255, 255, 255, (sAlpha * 0.6f).toInt())
                    val gl = (marbleR * 1.4f).toInt()
                    g2.drawLine(px.toInt(), (py - gl).toInt(), px.toInt(), (py + gl).toInt())
                    g2.drawLine((px - gl).toInt(), py.toInt(), (px + gl).toInt(), py.toInt())
                }
            }
        }
        g2.stroke = savedStroke
    }
}

class LogoAnimPreviewPanel : JPanel() {

    var rotSpeed: Float      = 0.03f
    var breatheAmp: Float    = 0.05f
    var breatheSpeed: Float  = 0.70f
    var glitchFreq: Float    = 0.08f
    var noiseCount: Int      = 12
    var particleCount: Int   = 4
    var trailLen: Int        = 8
    var orbitSpeed: Float    = 2.0f
    var marbleCount: Int     = 0

    private var angle      = 0f
    private var noiseFrame = 0

    private val ticker = Timer(16) {
        angle = (angle + rotSpeed) % (2f * Math.PI.toFloat())
        noiseFrame++
        repaint()
    }

    init {
        isOpaque = false
        val d = 90
        preferredSize = Dimension(d, d)
        minimumSize   = Dimension(d, d)
        maximumSize   = Dimension(d, d)
    }

    override fun addNotify() {
        super.addNotify()
        angle = 0f; noiseFrame = 0
        ticker.restart()
    }

    override fun removeNotify() {
        super.removeNotify()
        ticker.stop()
    }

    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.setRenderingHint(RenderingHints.KEY_RENDERING,    RenderingHints.VALUE_RENDER_QUALITY)
        val r = minOf(width, height) / 2f * 0.88f
        LogoRenderer.drawClaudeLogo(
            g2, width / 2, height / 2, r,
            angle, noiseFrame,
            breatheAmp, breatheSpeed, glitchFreq, noiseCount,
            particleCount, trailLen, orbitSpeed, marbleCount
        )
        g2.dispose()
    }
}
