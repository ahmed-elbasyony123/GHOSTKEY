package com.ghostkey.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ghostkey.app.net.RelayStatus
import com.ghostkey.app.ui.motion.GhostSprings
import com.ghostkey.app.ui.motion.rememberReducedMotion
import com.ghostkey.app.ui.theme.GhostTheme
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

enum class OwlyMood {
    WAVING,
    CURIOUS,
    SHY_PIN,
    KEYGEN,
    VERIFIED,
    LOCKED
}

/**
 * Pre-parsed 240x240 SVG paths from `website/public/owly-guardian.svg` so drawing
 * allocates zero Path objects per frame. Stray torso speckles from `head-base` and
 * `nose-v` are separated onto `torsoSpeckles` so head tilts stay razor-clean.
 */
private object OwlyGuardianPaths {
    private fun parse(d: String): Path = PathParser().parsePathString(d).toPath()

    // Tail
    val tailInk = parse("M 112.0 225.5 C 115.6 229.1 115.3 231.0 121.1 230.2 C 122.7 230.0 124.2 229.9 125.4 228.8 C 126.7 227.7 127.4 226.1 128.5 224.9 C 130.3 225.1 132.3 225.5 134.0 224.7 C 139.2 222.3 146.9 211.8 146.2 206.0 C 146.1 205.1 145.8 204.0 145.0 203.4 C 144.1 202.7 136.7 202.3 135.3 202.3 C 134.1 202.3 132.9 201.7 131.7 201.6 C 127.6 200.9 123.2 200.6 119.1 200.4 C 117.7 200.3 116.2 200.3 114.9 200.4 C 114.2 200.4 113.4 200.8 112.7 200.7 C 111.6 200.7 110.2 200.0 109.1 200.2 C 108.4 200.3 108.0 200.9 107.4 201.2 C 106.4 201.6 104.9 201.4 104.0 201.3 C 102.1 201.3 94.9 200.3 93.8 201.4 C 91.3 203.9 94.2 209.5 95.4 212.0 C 97.2 215.8 100.0 219.7 103.3 222.4 C 104.1 223.0 104.9 223.3 105.7 223.9 C 106.3 224.3 106.9 225.1 107.6 225.3 C 109.1 225.8 110.5 225.7 112.0 225.5 Z")
    val tailFeather1 = parse("M 98.8 204.5 C 99.3 206.8 100.9 205.6 102.4 206.4 C 104.1 207.3 103.3 208.1 105.8 208.0 C 105.7 206.9 105.4 205.8 104.9 204.7 C 103.0 204.5 100.7 204.2 98.8 204.5 Z")
    val tailFeather2 = parse("M 98.1 204.5 C 97.9 209.3 105.9 219.1 110.3 220.6 C 110.2 219.9 109.8 219.5 109.6 218.9 C 109.3 218.0 109.2 217.0 108.8 216.1 C 108.6 215.7 108.2 215.5 108.1 215.1 C 107.8 214.5 108.0 213.9 107.8 213.4 C 107.4 211.8 106.8 210.2 106.1 208.7 C 105.4 208.3 104.2 208.2 103.5 207.7 C 103.1 207.4 102.9 206.8 102.5 206.5 C 100.9 205.5 100.4 206.8 98.1 204.5 Z")
    val tailFeather3 = parse("M 110.4 205.1 C 110.4 210.9 114.1 222.1 119.1 225.5 C 119.7 223.7 119.3 208.3 119.1 205.5 C 116.5 205.1 113.0 204.8 110.4 205.1 Z")
    val tailFeather4 = parse("M 121.5 221.9 C 121.3 223.1 121.3 224.2 121.7 225.1 C 122.7 224.1 122.4 222.9 121.5 221.9 Z")
    val tailFeather5 = parse("M 121.3 205.7 C 121.0 207.7 120.7 218.2 121.2 220.1 C 121.3 220.5 122.2 223.3 122.4 223.5 C 122.6 223.7 122.8 223.5 122.9 223.6 C 123.1 222.6 122.7 222.3 122.4 221.2 C 122.7 221.3 123.7 221.8 124.2 221.7 C 126.9 220.9 130.2 208.8 130.0 206.1 C 127.3 205.7 124.0 205.4 121.3 205.7 Z")
    val tailFeather6 = parse("M 135.1 206.6 C 134.0 209.3 130.5 217.7 130.5 220.1 C 134.4 220.4 140.4 210.7 141.3 207.2 C 139.6 206.5 137.1 206.4 135.1 206.6 Z")

    // Perch
    val perchTop = parse("M 201.2 185.7 C 193.9 188.0 186.7 190.2 179.5 192.6 C 175.9 193.7 171.0 195.8 167.3 196.3 C 165.6 196.6 163.7 196.4 161.9 196.4 C 157.4 196.4 152.8 196.2 148.2 196.2 C 143.3 196.1 138.2 196.7 133.3 196.2 C 132.8 196.1 132.8 195.5 132.3 195.4 C 130.1 195.2 127.8 195.5 125.6 195.4 C 124.8 195.4 123.9 195.0 123.2 194.9 C 121.0 194.5 118.5 194.6 116.4 194.7 C 116.1 195.0 115.7 195.2 115.4 195.6 C 111.1 195.7 106.8 195.6 102.4 195.6 C 99.7 195.6 96.8 195.8 94.1 195.4 C 93.9 194.5 94.0 193.7 94.0 192.8 C 89.7 191.7 84.9 192.0 80.4 191.2 C 73.6 190.0 66.6 189.6 59.8 188.7 C 55.4 188.1 50.4 187.2 46.0 187.7 C 44.0 189.8 38.4 197.0 37.5 199.4 C 40.7 199.5 44.2 198.8 47.5 198.4 C 52.8 197.8 58.3 197.7 63.7 197.5 C 73.1 197.0 82.6 197.6 91.9 198.2 C 96.9 198.5 101.9 198.1 106.8 198.3 C 106.9 198.4 107.2 199.2 107.4 199.3 C 108.2 199.9 115.6 200.0 117.1 200.2 C 123.8 201.0 130.5 201.3 137.2 201.7 C 137.7 201.7 137.9 202.2 138.4 202.2 C 140.7 202.5 143.1 202.7 145.4 203.0 C 152.2 203.9 159.1 204.2 165.8 205.3 C 171.9 206.4 178.1 207.0 184.2 207.8 C 188.6 208.4 193.3 209.6 197.7 209.6 C 199.8 207.5 202.1 204.2 203.3 201.5 C 201.4 200.9 199.1 201.1 197.1 201.0 C 192.7 200.7 188.1 200.6 183.9 200.0 C 183.8 199.5 183.4 198.6 183.9 198.1 C 184.6 197.2 186.2 196.6 187.2 196.0 C 188.8 194.9 201.5 186.7 201.6 186.0 C 201.6 185.6 201.2 185.8 201.2 185.7 Z")

    // Torso
    val torsoInk = parse("M 139.4 194.5 C 137.7 196.6 137.0 200.3 136.9 202.9 C 137.8 203.3 143.6 204.1 144.5 203.9 C 144.9 203.9 145.0 203.6 145.2 203.3 C 143.3 202.2 140.0 202.8 137.8 201.9 C 138.1 201.1 138.5 200.5 139.0 199.7 C 141.1 199.2 143.1 200.4 144.8 199.8 C 143.6 197.9 141.8 194.6 139.4 194.5 Z M 95.7 201.2 C 97.5 202.3 100.7 202.1 102.8 201.7 C 103.1 199.2 102.9 196.5 101.3 194.5 C 100.5 194.5 100.1 194.5 99.4 194.9 C 98.2 195.7 96.1 199.9 95.7 201.2 Z M 94.1 97.4 C 93.7 101.1 96.6 106.7 97.4 110.8 C 97.7 112.7 98.5 117.4 98.4 119.2 C 98.3 120.4 97.6 121.5 97.4 122.6 C 97.3 124.0 97.5 125.5 97.4 126.8 C 97.4 128.0 97.0 129.3 96.9 130.5 C 94.6 132.6 92.6 138.4 92.7 141.6 C 93.4 142.1 94.2 142.5 94.9 142.9 C 95.8 146.3 95.6 150.2 95.9 153.6 C 96.4 158.2 97.6 162.6 98.3 167.2 C 98.7 169.2 99.1 171.5 99.8 173.4 C 101.0 176.1 102.5 178.7 103.9 181.2 C 105.4 183.6 108.0 184.4 110.0 186.3 C 113.5 189.4 113.8 190.7 115.9 194.5 C 118.7 194.7 121.7 195.0 124.6 194.9 C 126.2 192.3 126.9 190.4 129.0 187.8 C 130.7 185.7 133.3 184.5 135.4 182.9 C 136.6 182.0 139.7 175.8 140.3 174.2 C 141.0 172.5 141.2 170.7 141.6 169.0 C 142.9 163.3 143.8 157.7 144.6 152.0 C 144.9 150.0 144.8 145.0 145.5 143.4 C 145.9 142.6 147.1 142.0 147.8 141.6 C 147.8 139.9 146.4 134.2 145.5 132.7 C 145.0 131.8 143.8 131.1 143.4 130.2 C 142.8 128.9 143.4 125.6 143.1 123.9 C 142.9 122.6 141.9 121.0 142.0 119.7 C 142.0 116.4 143.3 110.2 144.1 106.8 C 144.9 103.5 146.8 100.8 146.4 97.2 C 141.5 95.4 129.8 101.1 125.6 104.0 C 123.7 105.3 122.3 107.5 120.1 108.3 C 118.1 107.2 116.7 105.2 114.7 103.8 C 110.5 100.9 99.0 95.5 94.1 97.4 Z")
    val belly1 = parse("M 100.3 196.7 C 99.6 197.3 99.3 197.7 99.0 198.6 C 99.8 198.7 100.3 198.8 101.1 198.6 C 101.0 197.6 100.9 197.3 100.3 196.7 Z")
    val belly2 = parse("M 97.4 135.1 C 96.8 136.4 95.4 140.0 95.4 141.4 C 95.4 142.8 96.1 144.4 96.2 145.8 C 98.0 159.6 105.1 175.5 113.5 186.5 C 114.9 188.4 116.1 190.5 117.7 192.2 C 119.3 192.3 120.9 192.4 122.4 192.4 C 124.1 191.1 125.3 189.0 126.6 187.2 C 135.1 175.0 141.5 161.3 144.1 146.6 C 144.4 145.0 145.0 143.1 145.0 141.5 C 145.0 139.9 143.7 136.5 143.1 135.1 C 142.2 136.1 141.8 137.6 141.2 139.0 C 140.3 140.8 139.3 142.7 138.2 144.3 C 134.2 150.0 129.2 154.2 123.6 157.8 C 122.4 158.6 121.4 159.8 120.4 160.7 C 113.8 155.8 107.1 151.3 102.4 144.3 C 100.6 141.7 99.1 137.0 97.4 135.1 Z")
    val belly3 = parse("M 140.1 196.7 C 139.8 197.5 139.5 198.3 139.2 199.1 C 140.2 199.4 141.0 199.5 142.0 199.4 C 141.6 198.3 141.0 197.3 140.1 196.7 Z")
    val chestShield1 = parse("M 101.4 123.6 C 100.8 135.3 107.2 145.6 114.6 154.3 C 116.3 156.3 118.0 158.7 120.3 160.0 C 122.4 158.5 124.0 156.5 125.7 154.5 C 131.9 147.3 137.5 139.3 138.7 129.6 C 139.0 127.6 139.4 126.1 138.8 124.2 C 136.9 124.7 134.6 127.6 132.8 128.8 C 131.1 130.0 128.6 130.7 127.1 131.8 C 124.6 133.5 122.8 136.3 120.1 137.6 C 117.7 135.9 115.7 133.4 113.2 131.7 C 112.8 131.5 112.4 131.5 112.0 131.3 C 110.3 130.3 108.3 129.3 106.7 128.0 C 105.0 126.7 103.2 124.7 101.4 123.6 Z")
    val chestShield2 = parse("M 97.6 99.8 C 97.6 100.9 99.9 105.1 100.4 106.9 C 101.4 110.0 101.3 113.4 102.5 116.5 C 104.1 120.8 106.6 124.2 109.4 127.7 C 109.9 128.2 110.5 128.3 110.9 128.8 C 113.6 132.0 116.6 135.2 120.1 137.5 C 123.4 136.0 126.1 132.6 128.5 129.9 C 129.3 129.0 130.4 128.5 131.2 127.6 C 131.4 127.3 131.5 126.9 131.7 126.6 C 132.5 125.6 133.4 124.8 134.2 123.8 C 136.1 121.2 137.7 118.1 138.5 115.0 C 139.2 112.3 139.4 109.6 140.1 107.0 C 140.6 105.5 141.2 103.9 141.8 102.4 C 142.2 101.4 142.9 100.9 143.0 99.9 C 138.6 99.6 128.5 105.4 125.3 108.5 C 123.4 110.3 122.0 112.6 120.2 114.5 C 117.2 111.1 115.6 108.2 111.5 105.9 C 110.6 105.4 109.8 104.4 108.7 103.9 C 107.9 103.4 107.0 103.4 106.1 102.9 C 105.8 102.7 105.6 102.4 105.3 102.1 C 103.1 100.9 99.9 100.0 97.6 99.8 Z")

    // Left Leg
    val toeLeft1Ink = parse("M 101.3 183.0 C 99.3 185.3 98.8 188.6 96.0 190.4 C 94.8 191.1 93.4 191.4 92.4 192.0 C 92.9 192.3 93.5 192.6 94.1 192.8 C 93.9 194.7 93.9 196.2 94.2 198.1 C 93.4 198.2 92.4 198.3 91.6 198.5 C 91.8 199.7 92.4 200.7 93.4 201.4 C 96.2 203.6 97.7 198.9 98.8 197.3 C 99.2 196.8 99.5 196.2 100.0 195.8 C 100.3 195.4 100.8 195.4 101.1 195.0 C 102.9 192.4 105.3 184.4 101.3 183.0 Z")
    val toeLeft1Fill = parse("M 102.8 187.6 C 99.0 188.7 94.2 193.0 96.6 197.3 C 97.8 196.3 98.4 194.5 99.6 193.3 C 100.3 192.5 101.9 191.9 102.4 191.0 C 103.0 190.1 102.9 188.3 102.8 187.6 Z")
    val toeLeft2Ink = parse("M 101.3 182.9 C 101.5 184.3 102.8 185.7 102.8 187.2 C 102.7 188.3 102.5 190.0 102.1 190.9 C 101.6 192.1 100.4 193.3 100.5 194.7 C 100.5 195.7 101.6 197.0 101.9 198.0 C 102.3 199.2 102.2 200.5 102.3 201.7 C 104.4 202.5 109.2 203.0 109.2 199.9 C 108.6 199.7 107.9 199.4 107.2 199.2 C 107.3 197.9 108.6 195.6 108.6 195.2 C 108.6 192.6 106.8 189.6 106.1 187.1 C 105.6 185.6 106.1 183.7 105.8 182.2 C 104.3 181.9 102.7 182.3 101.3 182.9 Z")
    val toeLeft2Fill = parse("M 104.9 187.0 C 104.3 187.1 103.8 187.3 103.3 187.5 C 102.3 191.0 101.9 196.1 104.4 198.9 C 104.9 197.9 106.7 192.0 106.7 191.1 C 106.8 190.2 106.1 188.0 105.6 187.2 C 105.4 186.9 105.1 187.1 104.9 187.0 Z")
    val toeLeft3Ink = parse("M 105.6 182.4 C 104.1 186.9 106.8 191.2 107.8 195.5 C 109.5 195.9 110.6 198.4 111.8 199.5 C 110.8 199.8 109.6 199.6 108.5 200.0 C 108.7 200.3 108.5 200.5 108.8 200.8 C 110.0 202.1 114.9 201.5 116.2 200.6 C 115.3 200.1 113.9 200.0 113.0 199.5 C 113.5 198.9 114.4 198.2 114.9 197.4 C 115.6 196.3 115.8 195.1 116.6 194.2 C 116.1 193.0 115.8 191.7 115.1 190.6 C 113.3 187.6 109.0 183.1 105.6 182.4 Z")
    val toeLeft3Fill = parse("M 105.8 187.2 C 106.0 188.3 106.2 189.8 106.8 190.8 C 107.5 191.7 109.1 192.4 109.9 193.2 C 111.0 194.4 111.4 196.1 112.6 197.0 C 116.5 192.3 110.4 187.0 105.8 187.2 Z")

    // Right Leg
    val toeRight1Ink = parse("M 125.5 201.2 C 126.9 202.1 128.9 202.1 130.5 201.6 C 129.0 201.2 126.8 201.0 125.5 201.2 Z M 133.6 183.0 C 128.9 185.4 125.5 189.7 123.9 194.7 C 125.3 195.3 125.4 197.0 126.5 198.3 C 129.5 201.9 130.9 196.0 133.0 195.2 C 133.5 193.5 135.5 188.4 135.2 187.0 C 135.1 186.3 134.6 185.7 134.5 185.0 C 134.3 184.5 134.5 183.4 134.1 183.1 C 134.0 183.0 133.7 183.1 133.6 183.0 Z")
    val toeRight1Fill = parse("M 128.4 197.2 C 129.4 196.0 130.0 194.2 131.2 192.9 C 131.9 192.1 133.1 191.7 133.7 190.8 C 134.3 189.9 134.5 188.4 134.7 187.3 C 129.9 187.0 124.5 192.8 128.4 197.2 Z")
    val toeRight2Ink = parse("M 133.7 183.0 C 133.5 184.7 134.4 187.2 134.3 187.7 C 133.9 189.6 132.0 193.1 132.3 194.9 C 132.3 195.3 132.7 195.4 132.8 195.8 C 133.4 197.4 134.0 199.7 134.1 201.5 C 133.4 201.6 132.8 201.9 132.3 202.2 C 133.6 203.2 135.9 203.4 137.5 202.9 C 138.3 200.1 138.9 197.3 140.2 194.7 C 140.0 194.0 139.9 193.0 139.5 192.3 C 139.2 192.0 138.7 192.0 138.6 191.6 C 138.2 190.5 137.6 188.3 137.8 187.2 C 138.0 185.6 139.3 184.5 139.2 182.9 C 137.3 182.1 135.4 181.6 133.7 183.0 Z")
    val toeRight2Fill = parse("M 135.1 187.1 C 134.6 188.2 134.0 189.6 133.9 190.8 C 133.8 191.3 136.0 198.3 136.3 198.9 C 138.9 195.8 138.3 191.2 137.3 187.5 C 136.5 187.2 135.9 187.1 135.1 187.1 Z")
    val toeRight3Ink = parse("M 138.8 183.2 C 136.5 185.8 136.9 189.1 137.8 192.3 C 138.0 192.8 138.6 192.8 138.8 193.2 C 139.1 193.8 139.2 194.5 139.5 195.0 C 139.9 195.6 140.7 195.8 141.1 196.4 C 142.2 197.8 142.8 199.2 144.3 200.1 C 146.0 199.3 146.3 198.0 146.9 196.3 C 147.8 196.2 148.7 196.1 149.5 196.1 C 149.7 194.6 149.4 193.2 148.9 191.7 C 147.3 191.1 145.6 190.9 144.1 189.9 C 141.4 188.2 141.0 184.3 138.8 183.2 Z")
    val toeRight3Fill = parse("M 137.6 187.5 C 137.6 188.7 137.8 190.0 138.1 191.2 C 141.0 192.5 141.9 195.3 144.0 197.4 C 146.2 193.1 141.6 188.3 137.6 187.5 Z")

    // Left Wing
    val wingLeftForearmInk = parse("M 82.6 95.2 C 80.6 98.0 78.1 100.5 76.1 103.4 C 71.6 109.8 66.1 122.1 66.9 129.9 C 67.9 130.1 69.1 130.1 70.2 130.2 C 70.4 133.7 70.2 137.2 70.6 140.7 C 71.1 143.8 71.6 147.1 72.4 150.1 C 72.6 150.7 73.0 151.2 73.1 151.7 C 73.3 152.5 73.2 153.3 73.4 154.0 C 77.2 153.2 80.1 143.5 82.8 140.7 C 82.7 143.7 78.2 150.6 76.5 153.4 C 75.8 154.4 74.5 155.9 74.5 157.1 C 74.3 159.6 75.9 163.6 76.7 166.1 C 77.2 167.6 77.5 170.2 78.6 171.4 C 78.8 171.7 79.0 171.5 79.2 171.6 C 79.4 171.5 79.6 171.6 79.8 171.4 C 80.2 170.9 80.4 170.0 80.6 169.4 C 82.1 165.9 83.5 162.4 84.7 158.8 C 85.1 157.5 85.3 156.1 85.9 154.9 C 86.6 155.4 87.0 155.6 87.9 155.7 C 89.0 154.5 89.4 152.8 90.0 151.2 C 91.6 147.0 92.9 142.8 94.2 138.6 C 94.7 137.1 94.8 135.3 95.5 133.9 C 96.0 132.8 96.7 132.1 97.6 131.3 C 97.8 130.1 98.1 128.8 98.1 127.7 C 98.2 126.2 97.9 124.7 98.2 123.3 C 98.4 122.1 99.2 120.8 99.3 119.7 C 99.4 118.0 98.8 116.2 98.5 114.5 C 98.2 112.1 98.1 109.8 97.5 107.4 C 97.0 105.0 95.9 102.9 95.1 100.6 C 94.8 99.5 94.8 98.3 94.5 97.2 C 91.6 95.2 86.1 95.0 82.6 95.2 Z")
    val wingLeftFill = parse("M 81.8 137.1 C 80.3 138.8 73.6 149.0 73.3 150.8 C 73.4 150.7 73.6 150.9 73.8 150.6 C 74.9 149.1 81.8 138.4 82.0 137.4 C 82.1 137.2 81.8 137.1 81.8 137.1 Z M 89.4 107.0 C 82.8 110.7 70.0 121.6 70.9 129.9 C 76.0 130.7 81.7 130.0 86.8 130.1 C 86.8 133.9 84.5 137.3 83.8 140.9 C 85.2 141.0 86.7 141.1 88.1 140.8 C 89.7 135.7 92.7 110.4 89.4 107.0 Z")
    val wingLeftEdge = parse("M 91.1 100.2 C 83.1 103.4 75.9 110.6 73.1 118.8 C 72.6 120.3 71.9 121.9 72.0 123.5 C 73.5 122.2 74.7 119.8 76.1 118.1 C 79.5 113.6 84.7 109.0 89.8 106.7 C 90.5 108.4 90.5 110.3 90.7 112.1 C 92.1 122.7 89.5 133.2 87.8 143.6 C 87.3 146.8 85.9 150.2 86.0 153.3 C 87.6 151.2 88.3 147.7 89.2 145.1 C 93.2 133.0 96.4 119.6 93.6 107.0 C 93.1 104.8 92.7 101.8 91.1 100.2 Z")
    val wingLeftBlade1Ink = parse("M 67.0 129.5 C 66.0 134.9 67.0 141.4 68.4 146.8 C 69.0 149.0 70.2 151.7 70.3 153.9 C 70.0 153.8 69.3 153.7 69.0 153.6 C 70.1 155.8 71.8 155.1 73.7 154.1 C 73.8 153.2 73.6 151.9 73.9 151.1 C 74.6 149.3 78.4 143.6 79.7 142.0 C 79.9 141.7 80.3 141.7 80.5 141.5 C 81.2 140.8 81.9 139.4 82.3 138.6 C 82.8 138.4 83.3 138.2 83.8 138.1 C 84.8 135.7 87.1 132.2 87.1 129.6 C 84.0 128.9 70.5 129.1 67.0 129.5 Z")
    val wingLeftBlade1Fill = parse("M 71.2 128.0 C 69.7 132.1 71.3 146.9 73.3 150.9 C 74.5 149.9 75.2 148.2 76.1 146.8 C 78.9 142.6 81.4 138.2 84.2 134.0 C 85.0 132.7 85.7 131.2 86.7 130.1 C 86.9 132.3 85.6 134.7 85.4 136.9 C 87.7 133.8 88.9 131.9 88.4 128.0 C 84.8 127.4 75.0 127.6 71.2 128.0 Z")
    val wingLeftBlade2Ink = parse("M 82.2 139.6 C 79.8 142.8 77.0 150.3 74.2 152.6 C 73.1 153.6 71.6 154.0 70.4 154.7 C 70.1 155.7 69.8 156.7 69.9 157.7 C 70.0 160.4 73.5 173.3 75.3 174.9 C 77.0 176.4 79.2 176.4 81.2 175.7 C 82.0 174.0 81.9 172.0 82.5 170.2 C 84.2 165.3 87.3 160.5 88.0 155.4 C 87.4 154.7 86.8 154.1 86.3 153.5 C 86.6 149.1 88.7 144.8 88.6 140.5 C 87.3 140.2 85.9 140.5 84.5 140.3 C 83.7 140.1 83.0 139.7 82.2 139.6 Z")
    val wingLeftBlade2Fill = parse("M 84.6 138.9 C 83.2 141.6 82.1 144.5 80.7 147.2 C 79.3 149.7 77.8 152.1 76.4 154.6 C 75.9 155.4 75.1 156.3 74.9 157.2 C 74.6 158.8 78.2 169.6 79.1 171.1 C 82.6 166.6 88.2 144.9 88.4 138.9 C 87.2 138.7 85.8 138.7 84.6 138.9 Z")
    val wingLeftBlade3Ink = parse("M 92.7 141.1 C 91.0 143.8 89.9 148.8 88.7 152.0 C 86.6 157.8 83.8 163.5 81.8 169.4 C 81.4 170.8 80.5 174.5 80.6 175.8 C 80.8 177.7 85.9 185.2 87.3 187.0 C 89.7 190.3 90.8 194.1 95.6 191.7 C 98.4 190.3 99.6 187.9 100.9 185.3 C 101.2 184.7 101.8 184.1 101.9 183.4 C 102.4 181.0 100.0 170.9 99.3 168.0 C 98.2 163.1 97.3 158.0 96.6 152.9 C 96.2 149.4 96.6 145.6 95.6 142.2 C 94.6 141.6 93.8 141.3 92.7 141.1 Z")
    val wingLeftBlade3Fill = parse("M 94.9 143.1 C 93.5 145.9 92.7 149.2 91.6 152.2 C 89.8 157.0 87.9 161.9 85.8 166.6 C 85.2 167.9 84.1 169.5 84.0 170.9 C 83.9 173.3 93.7 188.0 95.9 189.6 C 96.5 189.0 97.2 188.4 97.9 187.8 C 97.5 184.1 96.7 180.4 96.1 176.7 C 95.2 171.3 95.0 165.5 94.9 160.0 C 94.8 156.8 95.8 145.0 94.9 143.1 Z")

    // Right Wing
    val wingRightForearmInk = parse("M 146.0 97.0 C 145.7 98.4 145.6 99.9 145.2 101.2 C 144.7 102.8 143.9 104.3 143.4 105.9 C 142.7 108.3 142.6 110.7 142.2 113.2 C 141.9 115.1 141.4 117.0 141.2 118.9 C 141.1 121.0 142.1 122.7 142.4 124.8 C 142.6 126.7 142.2 128.9 142.6 130.8 C 142.8 131.5 144.7 132.9 145.2 134.2 C 146.6 138.7 149.9 152.9 152.5 155.7 C 153.3 155.6 153.8 155.3 154.5 154.9 C 155.0 156.1 155.2 157.6 155.7 158.9 C 156.7 161.9 157.9 164.9 159.0 167.8 C 159.4 168.9 159.7 170.6 160.5 171.4 C 160.7 171.7 160.9 171.5 161.1 171.6 C 162.6 170.6 162.8 168.1 163.4 166.3 C 164.2 163.9 166.0 159.3 165.7 156.8 C 165.5 155.5 164.1 153.9 163.5 152.8 C 161.3 149.1 158.7 145.1 157.4 140.9 C 158.6 139.7 158.0 138.8 157.5 137.4 C 159.4 139.6 161.3 142.8 162.5 145.4 C 162.1 145.7 161.7 146.2 161.4 146.5 C 161.7 148.1 163.9 152.0 165.1 153.3 C 165.7 153.8 166.2 153.8 166.8 153.9 C 167.7 149.7 168.8 145.2 169.5 140.7 C 170.0 137.3 169.8 133.7 170.0 130.3 C 171.0 130.1 172.2 130.1 173.2 129.9 C 173.5 127.5 172.9 125.0 172.4 122.6 C 170.5 111.9 164.3 103.0 157.3 95.0 C 153.8 94.8 149.1 95.0 146.0 97.0 Z")
    val wingRightFill = parse("M 163.6 145.5 C 164.0 147.1 165.6 149.7 166.9 150.8 C 166.6 149.2 164.8 146.7 163.6 145.5 Z M 150.8 107.1 C 148.2 114.0 150.1 133.6 152.4 140.9 C 153.8 141.0 155.2 141.1 156.5 140.8 C 155.6 137.2 154.0 133.9 153.5 130.1 C 158.2 130.0 164.7 130.8 169.2 129.9 C 169.3 128.6 169.4 126.6 168.9 125.4 C 166.5 119.5 156.7 109.1 150.8 107.1 Z")
    val wingRightEdge = parse("M 149.1 100.2 C 147.9 102.5 147.2 105.3 146.8 107.8 C 144.8 121.0 147.2 132.8 151.4 145.3 C 152.3 147.9 153.0 151.1 154.3 153.3 C 154.6 150.9 153.0 145.2 152.4 142.4 C 150.2 133.0 147.7 115.8 150.6 106.7 C 155.2 108.8 161.1 113.8 164.1 117.9 C 165.4 119.6 166.7 122.1 168.2 123.3 C 168.5 115.1 156.7 102.4 149.1 100.2 Z")
    val wingRightBlade1Ink = parse("M 153.4 129.6 C 153.3 131.7 159.6 145.3 161.2 146.8 C 161.5 147.1 162.3 146.9 162.6 146.9 C 162.3 147.3 162.3 147.7 162.2 148.2 C 163.2 148.4 163.8 148.2 164.6 149.2 C 164.8 149.4 164.7 149.7 165.0 149.9 C 166.7 151.3 166.2 151.9 166.5 154.0 C 168.0 155.0 169.5 155.7 170.8 154.1 C 170.7 154.1 170.8 153.9 170.5 153.9 C 170.3 153.9 169.9 154.1 169.8 153.8 C 169.6 153.3 171.2 148.9 171.4 148.0 C 172.6 143.0 174.6 134.4 173.2 129.5 C 170.0 129.1 156.2 128.9 153.4 129.6 Z")
    val wingRightBlade1Fill = parse("M 151.9 128.0 C 151.3 131.8 153.0 134.3 155.2 137.3 C 154.8 134.9 153.7 132.5 153.6 130.1 C 154.9 131.4 155.9 133.6 157.0 135.3 C 158.6 138.1 160.4 140.7 162.1 143.4 C 163.5 145.9 164.9 148.8 166.8 150.9 C 169.1 146.9 170.4 132.4 169.0 128.0 C 165.4 127.4 155.7 127.5 151.9 128.0 Z")
    val wingRightBlade2Ink = parse("M 157.6 139.6 C 155.7 140.4 153.9 140.1 151.9 140.5 C 151.9 144.7 153.7 149.1 154.2 153.3 C 153.6 154.0 152.9 154.7 152.4 155.4 C 153.2 160.5 156.0 165.2 157.7 170.0 C 158.3 171.8 158.2 173.8 158.9 175.6 C 160.8 176.5 163.4 176.4 165.0 174.7 C 167.0 172.6 170.0 161.0 170.3 157.8 C 170.4 156.7 170.1 155.6 169.8 154.6 C 168.6 154.0 166.9 153.5 165.9 152.6 C 164.3 151.0 161.2 145.0 160.1 142.8 C 159.6 141.9 159.1 140.4 158.4 139.7 C 158.1 139.5 157.9 139.6 157.6 139.6 Z")
    val wingRightBlade2Fill = parse("M 152.0 138.9 C 152.3 145.3 157.5 166.2 161.1 171.1 C 162.1 169.8 165.6 158.6 165.3 157.0 C 164.9 155.5 160.5 148.5 159.4 146.6 C 158.0 144.1 157.1 141.4 155.9 138.9 C 154.6 138.7 153.3 138.7 152.0 138.9 Z")
    val wingRightBlade3Ink = parse("M 147.0 141.1 C 146.3 141.4 145.0 141.9 144.7 142.8 C 144.3 144.4 144.5 146.2 144.3 147.8 C 143.8 151.3 143.4 154.8 142.9 158.3 C 142.2 163.5 140.6 168.5 139.6 173.6 C 139.3 174.8 139.3 176.1 139.1 177.4 C 138.7 179.1 138.1 181.5 138.4 183.2 C 138.6 184.2 139.4 185.2 139.9 186.0 C 140.4 186.9 140.7 187.9 141.3 188.8 C 143.0 191.1 146.3 192.3 149.0 192.3 C 150.9 190.3 159.4 178.0 159.7 175.7 C 159.8 175.2 158.7 170.1 158.5 169.4 C 157.6 166.9 156.4 164.4 155.4 162.0 C 154.2 159.0 153.2 155.9 152.0 152.9 C 150.9 150.0 150.0 147.0 148.9 144.0 C 148.6 143.2 148.5 142.3 148.1 141.5 C 147.8 141.0 147.5 141.2 147.0 141.1 Z")
    val wingRightBlade3Fill = parse("M 145.4 143.3 C 145.1 145.2 145.3 147.3 145.3 149.3 C 145.3 154.0 145.5 158.9 145.3 163.7 C 145.0 168.8 144.6 173.9 143.9 179.0 C 143.5 181.9 142.8 184.8 142.5 187.7 C 143.2 188.4 143.8 189.0 144.6 189.4 C 146.7 187.7 156.0 173.6 156.3 171.1 C 156.3 171.0 156.3 170.9 156.3 170.8 C 155.8 168.5 154.1 165.6 153.2 163.4 C 151.0 158.1 148.8 152.8 147.1 147.3 C 146.7 146.0 146.2 144.3 145.4 143.3 Z")

    // Head (clean contour only — stray chest/foot speckles removed)
    val headBase = parse("M 68.7 33.4 C 68.1 34.2 67.2 34.9 66.5 35.7 C 67.7 40.0 70.4 44.6 73.7 47.5 C 75.1 48.8 76.9 49.9 78.2 51.2 C 77.1 53.6 75.2 55.8 74.0 58.4 C 69.9 67.6 69.7 78.8 75.4 87.5 C 76.3 89.0 77.4 90.6 78.6 91.9 C 79.9 93.2 81.6 94.3 82.4 95.8 C 85.2 96.0 88.3 96.0 91.0 96.7 C 92.1 96.9 93.1 97.8 94.1 97.9 C 94.9 98.0 95.7 97.6 96.4 97.6 C 99.2 97.9 102.2 98.9 104.8 100.0 C 104.3 100.4 104.3 100.6 104.1 101.2 C 105.2 101.7 105.5 101.5 105.9 100.4 C 108.7 101.5 111.6 102.7 114.0 104.6 C 116.2 106.1 117.7 108.5 120.2 109.4 C 122.6 108.5 124.2 106.4 126.2 104.8 C 129.8 102.1 133.9 100.5 138.1 99.1 C 138.6 100.5 138.7 100.7 140.0 100.0 C 139.8 99.5 139.6 99.1 139.3 98.8 C 140.2 98.5 141.3 98.1 142.3 97.9 C 142.6 98.8 142.7 98.9 143.7 99.1 C 143.9 98.6 144.1 98.1 144.2 97.6 C 147.1 97.7 147.9 96.9 150.5 96.3 C 152.7 95.8 155.2 95.7 157.5 95.6 C 158.2 93.7 160.7 92.2 162.0 90.6 C 163.1 89.3 164.0 88.0 164.8 86.6 C 170.5 77.8 169.7 66.4 165.5 57.2 C 164.5 55.1 162.8 53.2 161.9 51.1 C 167.2 46.8 171.7 43.0 173.5 36.0 C 172.9 35.2 172.1 34.4 171.5 33.5 C 173.3 30.2 176.7 25.0 173.9 21.3 C 173.3 20.5 172.6 19.9 171.6 19.7 C 170.0 19.4 168.5 19.2 167.0 19.9 C 166.0 20.3 160.7 24.9 159.8 25.7 C 160.3 26.2 160.9 26.7 161.4 27.2 C 158.4 30.2 151.7 31.6 147.7 33.8 C 145.1 35.2 143.1 37.2 140.8 39.0 C 138.9 38.7 137.1 37.6 135.3 36.8 C 133.5 36.2 131.8 35.7 130.0 35.3 C 122.2 33.4 114.5 34.0 106.9 36.2 C 104.5 37.0 102.2 38.4 99.8 39.0 C 98.1 38.0 96.7 36.5 95.1 35.3 C 93.2 33.9 91.0 32.9 88.9 31.9 C 85.7 30.5 81.0 29.5 78.7 27.0 C 79.1 26.5 79.7 26.0 80.2 25.6 C 79.4 24.7 74.1 20.1 73.1 19.7 C 71.6 19.0 70.1 19.2 68.5 19.5 C 67.6 19.7 66.8 20.3 66.3 21.0 C 63.5 24.7 66.9 30.1 68.7 33.4 Z")
    val earLeftFill = parse("M 70.4 24.2 C 70.7 31.0 79.4 36.0 83.4 40.6 C 79.7 40.6 75.8 37.7 72.3 37.8 C 75.3 42.6 91.6 50.7 97.3 53.1 C 99.1 53.9 101.1 54.2 103.0 55.1 C 105.2 56.1 110.5 59.7 112.2 60.0 C 110.9 57.8 108.1 55.9 106.1 54.0 C 102.9 51.0 99.8 47.8 96.5 44.8 C 93.5 41.9 90.7 38.5 87.5 36.0 C 84.8 33.9 81.5 32.5 78.7 30.5 C 76.3 28.9 72.5 25.3 70.4 24.2 Z")
    val earRightFill = parse("M 169.5 24.4 C 166.8 26.6 164.1 28.9 161.2 30.8 C 158.5 32.6 155.4 34.0 152.8 36.0 C 149.7 38.4 147.1 41.7 144.2 44.4 C 140.9 47.4 137.8 50.6 134.5 53.7 C 132.4 55.7 129.3 57.9 127.8 60.4 C 130.0 59.8 133.9 56.8 136.4 55.6 C 138.5 54.5 140.8 54.0 143.0 53.1 C 148.0 51.1 166.0 42.0 168.0 37.7 C 164.4 38.1 160.7 40.7 157.0 40.6 C 157.8 39.5 159.0 38.7 160.0 37.7 C 163.5 34.4 168.1 30.9 169.6 26.2 C 169.7 25.7 170.0 25.1 169.9 24.6 C 169.8 24.4 169.5 24.5 169.5 24.4 Z")
    val faceDiscFill = parse("M 78.2 80.2 C 78.7 77.9 78.7 75.4 79.8 73.2 C 81.0 76.5 81.2 80.1 83.0 83.4 C 86.7 90.1 94.0 93.9 101.1 95.9 C 104.5 97.0 108.1 97.7 111.4 99.3 C 114.8 100.9 117.5 103.1 120.1 105.7 C 122.4 104.0 124.4 101.8 127.0 100.3 C 131.2 98.1 135.6 97.1 140.0 95.6 C 147.5 93.1 154.9 88.5 158.1 81.0 C 159.2 78.4 159.5 75.6 160.4 73.1 C 161.5 75.1 161.1 78.0 162.1 79.8 C 164.4 75.6 164.2 68.3 162.3 63.8 C 155.4 47.5 140.2 52.4 128.7 60.4 C 125.7 62.4 123.1 65.1 120.2 67.2 C 117.0 65.2 114.3 62.0 111.1 59.8 C 98.6 51.6 82.5 47.6 77.1 66.0 C 76.0 69.7 75.8 77.3 78.2 80.2 Z M 120.2 72.4 C 122.4 71.4 124.4 69.6 126.4 68.1 C 130.6 65.2 134.8 62.0 139.5 59.8 C 139.9 59.7 140.0 59.2 140.4 59.1 C 142.1 58.5 144.1 58.0 145.8 57.3 C 146.3 57.1 147.1 57.4 147.6 57.3 C 148.3 57.2 149.4 56.8 150.1 56.8 C 151.4 56.9 154.1 57.9 155.3 58.6 C 153.7 59.2 151.3 58.9 150.0 60.4 C 150.1 61.4 150.5 62.1 150.8 63.1 C 151.2 64.1 151.0 67.6 150.8 68.8 C 149.5 76.5 140.8 81.2 133.7 78.1 C 131.3 77.1 129.8 75.3 127.9 73.6 C 127.3 75.5 128.1 77.3 127.6 79.1 C 127.4 79.8 126.7 80.6 126.3 81.2 C 125.0 83.3 123.8 85.7 122.7 88.0 C 121.9 89.7 121.3 91.7 120.2 93.1 C 118.6 90.5 117.5 87.5 116.0 84.8 C 115.0 82.9 113.4 81.0 112.8 79.0 C 112.2 77.3 113.2 75.4 112.5 73.8 C 111.5 74.3 111.3 75.2 110.5 75.9 C 109.6 76.8 107.8 77.7 106.6 78.2 C 100.6 80.7 94.2 77.7 90.8 72.5 C 90.0 71.3 89.5 68.3 89.4 66.8 C 89.0 64.4 90.4 62.2 90.5 60.0 C 88.8 59.5 86.7 59.2 84.9 58.7 C 86.2 57.7 87.6 57.7 89.3 57.3 C 89.6 57.3 89.8 56.9 90.1 56.8 C 91.1 56.6 91.8 57.2 92.7 57.3 C 100.6 58.4 107.6 63.3 113.8 68.0 C 115.9 69.5 118.0 71.3 120.2 72.4 Z")

    // Eyes
    val eyeLeftSocket = parse("M 92.9 59.6 C 91.8 61.7 90.9 64.1 90.9 66.4 C 91.0 74.3 99.4 80.3 106.7 76.6 C 109.2 75.4 111.0 72.9 112.8 70.9 C 111.2 67.3 108.0 67.1 104.5 66.7 C 102.8 62.8 101.9 61.8 97.8 60.5 C 96.3 60.0 94.6 59.6 92.9 59.6 Z")
    val irisLeftMain = parse("M 94.0 61.7 C 88.1 69.7 99.0 80.4 107.3 74.7 C 108.7 73.7 109.8 72.5 110.0 71.0 C 109.0 71.1 108.4 71.1 107.4 70.5 C 106.3 71.3 105.2 72.2 103.7 72.6 C 100.0 73.6 96.3 70.6 96.0 66.9 C 95.9 65.4 96.5 63.3 97.0 62.1 C 95.9 62.3 95.1 61.9 94.0 61.7 Z")
    val irisLeftShade = parse("M 107.8 69.6 C 107.9 71.5 108.8 71.4 110.1 70.4 C 109.2 69.6 108.9 69.4 107.8 69.6 Z")
    val glintLeft = parse("M 99.2 62.4 C 98.6 62.7 98.2 62.8 97.7 63.2 C 97.4 64.4 97.5 64.8 98.4 65.6 C 99.8 65.8 100.1 65.6 100.8 64.4 C 100.5 63.2 100.4 62.9 99.2 62.4 Z")
    val eyelidLeftInk = parse("M 92.9 59.6 C 92.0 61.4 89.8 67.5 91.4 69.3 C 91.7 69.6 92.1 69.3 92.5 69.4 C 93.0 66.7 91.8 64.2 94.1 61.6 C 95.2 61.9 95.9 62.2 97.0 62.1 C 96.2 64.3 95.7 66.9 96.8 69.2 C 99.0 69.6 109.7 69.7 111.6 69.2 C 109.6 66.9 107.3 67.0 104.5 66.7 C 102.8 62.8 101.9 61.8 97.8 60.5 C 96.3 60.0 94.6 59.6 92.9 59.6 Z M 100.0 62.6 C 100.5 63.2 100.6 63.4 100.8 64.2 C 100.5 65.0 100.3 65.3 99.6 65.8 C 97.9 65.7 97.3 64.9 97.6 63.2 C 98.5 62.5 98.9 62.4 100.0 62.6 Z")

    val eyeRightSocket = parse("M 140.0 62.6 C 137.4 62.5 135.4 62.6 134.1 65.3 C 133.8 65.7 133.6 66.3 133.2 66.6 C 132.7 66.9 131.9 67.0 131.3 67.2 C 129.7 67.8 128.3 69.3 127.5 70.8 C 129.2 72.9 131.1 75.4 133.6 76.6 C 140.7 80.2 148.3 74.9 149.4 67.6 C 149.8 64.9 148.7 62.0 147.7 59.6 C 144.5 58.9 142.2 60.5 140.0 62.6 Z")
    val irisRightMain = parse("M 146.8 62.8 C 145.8 63.2 144.9 63.6 144.0 64.1 C 145.5 71.4 139.2 75.3 133.4 70.7 C 132.3 70.8 131.3 71.0 130.4 71.5 C 131.0 73.2 132.4 74.5 134.1 75.4 C 140.2 78.4 146.4 74.2 147.8 68.1 C 148.2 66.3 147.9 64.2 146.8 62.8 Z")
    val irisRightShade1 = parse("M 145.5 61.1 C 144.6 61.4 143.8 61.8 143.1 62.4 C 143.3 63.0 143.4 63.3 143.9 63.8 C 145.0 63.5 146.0 63.1 146.9 62.3 C 146.5 61.4 146.4 61.4 145.5 61.1 Z")
    val irisRightShade2 = parse("M 131.9 69.1 C 131.0 69.6 130.5 70.0 130.0 70.9 C 131.1 71.1 131.9 70.9 132.9 70.4 C 132.7 69.5 132.7 69.6 131.9 69.1 Z")
    val glintRight = parse("M 136.4 64.0 C 135.9 64.9 135.9 64.9 136.2 65.8 C 137.2 65.9 137.2 65.9 137.9 65.3 C 137.6 64.2 137.5 64.1 136.4 64.0 Z")
    val eyelidRightInk = parse("M 140.1 62.6 C 137.2 62.5 135.4 62.7 134.0 65.4 C 133.8 65.8 133.6 66.3 133.2 66.6 C 131.5 67.6 130.3 67.4 128.9 69.1 C 130.0 69.2 131.1 69.0 132.2 69.1 C 135.9 69.2 140.0 69.7 143.7 69.1 C 144.8 66.4 144.0 64.8 143.0 62.4 C 143.9 61.6 144.8 61.2 146.1 61.1 C 148.1 63.3 147.9 66.3 147.8 69.1 C 148.2 69.1 148.6 69.4 149.0 69.1 C 150.6 68.0 148.3 61.0 147.7 59.6 C 144.5 58.9 142.2 60.5 140.1 62.6 Z M 136.5 63.9 C 137.6 64.1 137.7 64.2 137.9 65.4 C 137.2 65.9 137.2 65.9 136.4 65.9 C 135.8 65.0 135.8 64.8 136.5 63.9 Z")
    val closedEyeLeft = parse("M 92.5 67.8 Q 101.2 74.8 110.5 69.2")
    val closedEyeRight = parse("M 129.5 69.2 Q 138.8 74.8 147.5 67.8")

    // Beak
    val beakLowerFill = parse("M 117.2 80.1 C 117.8 82.2 118.8 84.8 120.2 86.4 C 121.6 84.9 122.7 82.2 123.1 80.1 C 121.3 79.9 119.1 79.9 117.2 80.1 Z")
    val beakUpperFill = parse("M 120.1 73.6 C 118.6 74.8 117.2 76.3 116.2 77.9 C 116.5 78.8 116.8 79.5 117.2 80.3 C 119.2 80.4 121.2 80.4 123.1 80.2 C 123.7 79.4 124.0 78.7 124.3 77.7 C 123.2 76.3 121.6 74.5 120.1 73.6 Z")

    // Badges (centered at 0,0, drawn translated to 178,152)
    val verifiedCheck = parse("M -6 1 L -1 6 L 7 -5")
    val lockedPadlock = parse("M -4 -1 V -4 A 4 4 0 0 1 4 -4 V -1 M -6 -1 H 6 V 7 H -6 Z")

    // Compact 64x64 Mini Badge silhouette
    val miniBody = parse("M 17 14 L 25 22 C 28 20 36 20 39 22 L 47 14 C 48 21 46 27 44 31 C 45 38 41 48 32 52 C 23 48 19 38 20 31 C 18 27 16 21 17 14 Z")
    val miniFace = parse("M 21 25 C 19 30 22 37 32 40 C 42 37 45 30 43 25 C 39 22 35 25 32 28 C 29 25 25 22 21 25 Z")
    val miniBeak = parse("M 32 31 L 34.2 34 L 32 37.5 L 29.8 34 Z")

    // Exact Guardian Palette
    val ink = Color(0xFF020E1C)
    val perchColor = Color(0xFF334A62)
    val tail1 = Color(0xFF0E2F51)
    val tail2 = Color(0xFF1B5284)
    val tail3 = Color(0xFF184B7B)
    val tail4 = Color(0xFF10365C)
    val tail5 = Color(0xFF0D2B49)
    val tail6 = Color(0xFF184C7D)
    val bellyDark = Color(0xFF09223B)
    val bellyAccent = Color(0xFF15263B)
    val chestLower = Color(0xFFDBE6F0)
    val chestUpper = Color(0xFFF1F7FC)
    val wingFill = Color(0xFF14436F)
    val wingFillAlt = Color(0xFF144471)
    val wingEdge = Color(0xFF25B4F6)
    val earBlue = Color(0xFF226FAF)
    val faceWhite = Color(0xFFF1F7FD)
    val irisGold = Color(0xFFFDBD1B)
    val irisShade = Color(0xFFB86C18)
    val glintWhite = Color(0xFFF4F7FB)
    val beakAmber = Color(0xFFFDA619)
    val toeAmber = Color(0xFFFDA819)
    val haloCyan = Color(0xFF24B4F6)
    val haloKeygen = Color(0xFF38BDF8)
    val haloVerified = Color(0xFF22B853)
    val haloLocked = Color(0xFFE53935)
    val haloLockedNeutral = Color(0xFF2B5B84)
}

private val KeygenDashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
private val BadgeStroke = Stroke(width = 3f)
private val CheckStroke = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val PadlockStroke = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val KeygenRingStroke = Stroke(width = 1.8f, pathEffect = KeygenDashEffect)
private val VerifiedRingStroke = Stroke(width = 2.0f)
private val ClosedEyeStroke = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)

/**
 * GhostKey's 240x240 Rigged Guardian Owly ported from `website/public/owly-guardian.svg`
 * and `OwlyGuardian.tsx`, with calm animation pacing, zero per-frame path allocations,
 * exact anatomical pivots, stealth visor, and reduced-motion support.
 */
@Composable
fun OwlyMascot(
    mood: OwlyMood = OwlyMood.WAVING,
    hideEyes: Boolean = false,
    isStealth: Boolean = false,
    hopTrigger: Any? = mood,
    errorTrigger: Any? = null,
    isError: Boolean = false,
    size: Dp = 112.dp,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    val infinite = rememberInfiniteTransition(label = "OwlyGuardianLife")

    // Calm 3.8s breathing cycle (integer multiples of 2π prevent any wrap discontinuity)
    val breathPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(3800, easing = LinearEasing), RepeatMode.Restart),
        label = "OwlyBreath"
    )
    // Calm 2.6s wave / feather rhythm
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "OwlyWave"
    )
    // Slow 10s halo rotation for KEYGEN
    val keygenRingAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(10_000, easing = LinearEasing), RepeatMode.Restart),
        label = "OwlyKeygenRing"
    )
    // Visor glint sweep
    val glintSweep by infinite.animateFloat(
        initialValue = -0.25f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(tween(2800, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "OwlyVisorSweep"
    )

    // Natural blinking
    var isBlinking by remember { mutableStateOf(false) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            isBlinking = false
            return@LaunchedEffect
        }
        while (true) {
            delay(3400L)
            isBlinking = true
            delay(115L)
            isBlinking = false
            if ((System.currentTimeMillis() % 4L) == 0L) {
                delay(150L)
                isBlinking = true
                delay(95L)
                isBlinking = false
            }
        }
    }

    // Subtle hop on subsequent hopTrigger changes (skips initial mount)
    val hopOffset = remember { Animatable(0f) }
    var hopMounted by remember { mutableStateOf(false) }
    LaunchedEffect(hopTrigger, reducedMotion) {
        if (!hopMounted) {
            hopMounted = true
            return@LaunchedEffect
        }
        if (reducedMotion) return@LaunchedEffect
        hopOffset.animateTo(-7f, tween(130, easing = FastOutSlowInEasing))
        hopOffset.animateTo(0f, GhostSprings.Bouncy)
    }

    // Head shake + brief shy peek on wrong PIN / error
    val headShake = remember { Animatable(0f) }
    val errorPeek = remember { Animatable(0f) }
    LaunchedEffect(errorTrigger, reducedMotion) {
        if (errorTrigger == null || errorTrigger == 0 || errorTrigger == false || reducedMotion) return@LaunchedEffect
        errorPeek.snapTo(1f)
        for (deg in listOf(-8f, 8f, -5.5f, 5.5f, -2.5f, 0f)) {
            headShake.animateTo(deg, tween(45, easing = FastOutSlowInEasing))
        }
        errorPeek.animateTo(0f, GhostSprings.Gentle)
    }

    val isShy = mood == OwlyMood.SHY_PIN || hideEyes
    val isWaving = mood == OwlyMood.WAVING
    val isCurious = mood == OwlyMood.CURIOUS
    val isKeygen = mood == OwlyMood.KEYGEN
    val isVerified = mood == OwlyMood.VERIFIED
    val isLocked = mood == OwlyMood.LOCKED

    val shyFraction by animateFloatAsState(
        targetValue = if (isShy) (1f - errorPeek.value * 0.35f) else 0f,
        animationSpec = GhostSprings.Snappy,
        label = "OwlyShy"
    )
    val stealthFraction by animateFloatAsState(
        targetValue = if (isStealth) 1f else 0f,
        animationSpec = GhostSprings.Snappy,
        label = "OwlyStealth"
    )
    val blinkScaleY by animateFloatAsState(
        targetValue = if (isBlinking || isShy) 0.04f else 1f,
        animationSpec = tween(120, easing = FastOutSlowInEasing),
        label = "OwlyBlink"
    )
    val eyeCloseFraction by animateFloatAsState(
        targetValue = if (isShy) (1f - errorPeek.value * 0.6f) else if (isBlinking) 1f else 0f,
        animationSpec = tween(130, easing = FastOutSlowInEasing),
        label = "OwlyEyeClose"
    )
    val badgeScale by animateFloatAsState(
        targetValue = if (isVerified || isLocked) 1f else 0f,
        animationSpec = GhostSprings.Bouncy,
        label = "OwlyBadge"
    )
    val haloTarget = when (mood) {
        OwlyMood.VERIFIED -> OwlyGuardianPaths.haloVerified
        OwlyMood.LOCKED -> if (isError) OwlyGuardianPaths.haloLocked else OwlyGuardianPaths.haloLockedNeutral
        OwlyMood.KEYGEN -> OwlyGuardianPaths.haloKeygen
        else -> OwlyGuardianPaths.haloCyan
    }
    val haloColor by animateColorAsState(
        targetValue = haloTarget,
        animationSpec = tween(320),
        label = "OwlyHaloColor"
    )
    val headMoodTilt by animateFloatAsState(
        targetValue = when (mood) {
            OwlyMood.CURIOUS -> -7.0f
            OwlyMood.VERIFIED -> -2.0f
            OwlyMood.KEYGEN -> 2.5f
            else -> 0f
        },
        animationSpec = GhostSprings.Gentle,
        label = "OwlyHeadTilt"
    )
    val legScaleY by animateFloatAsState(
        targetValue = if (isLocked) 0.94f else 1f,
        animationSpec = GhostSprings.Gentle,
        label = "OwlyLegScale"
    )

    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 240f
        val offsetX = (this.size.width - 240f * s) / 2f
        val offsetY = (this.size.height - 240f * s) / 2f

        val m = if (reducedMotion) 0f else 1f
        val sinBreath = sin(breathPhase) * m
        val sinWave = sin(wavePhase) * m
        val sinWave2 = sin(wavePhase * 2f) * m // integer harmonic -> seamless loop

        val rigBobY = (when {
            isLocked -> -1.4f * (sinBreath * 0.5f + 0.5f)
            isVerified -> -4.2f * (sinBreath * 0.5f + 0.5f)
            else -> -3.0f * (sinBreath * 0.5f + 0.5f)
        }) + hopOffset.value

        val haloScale = 1f + (if (isKeygen) 0.032f else 0.014f) * (sinBreath * 0.5f + 0.5f)
        val tailDeg = when {
            isWaving -> sinWave * 2.2f
            isKeygen -> sinWave * 3.5f
            else -> 0f
        }
        val headDeg = headMoodTilt + headShake.value + when {
            isCurious -> sinBreath * 1.8f
            isWaving -> sinBreath * 1.3f
            else -> 0f
        }
        val earLeftDeg = when {
            isCurious -> -5.5f
            isShy -> -3.5f * shyFraction
            else -> -1.8f * (sinBreath * 0.5f + 0.5f)
        }
        val earRightDeg = -earLeftDeg

        // Articulated left wing angles — keep wings snugly tucked in SHY_PIN so the owl silhouette stays full & dignified
        val leftWingDeg = (-5.5f * shyFraction) + when {
            isShy -> 0f
            isWaving -> 2.5f * (sinWave * 0.5f + 0.5f)
            isKeygen -> 4.0f * (sinWave * 0.5f + 0.5f)
            isVerified -> 5.5f
            else -> 0f
        }
        val leftForearmDeg = 0f
        val leftHandDeg = 0f
        val leftBladeBase = if (isKeygen && !isShy) 3.5f * (sinWave * 0.5f + 0.5f) else 0f

        // Articulated right wing angles (calm wave in WAVING, cozy inward tuck in SHY_PIN)
        val rightWingDeg = (5.5f * shyFraction) + when {
            isShy -> 0f
            isWaving -> -8f - 7f * (sinWave2 * 0.5f + 0.5f)
            isKeygen -> -4.0f * (sinWave * 0.5f + 0.5f)
            isVerified -> -5.5f
            else -> 0f
        }
        val rightForearmDeg = if (isWaving && !isShy) {
            -4f - 6f * (sinWave2 * 0.5f + 0.5f)
        } else 0f
        val rightHandDeg = if (isWaving && !isShy) {
            -2f - 4f * (sinWave2 * 0.5f + 0.5f)
        } else 0f
        val rightBladeBase = when {
            isShy -> 0f
            isWaving -> -4.5f * (sinWave2 * 0.5f + 0.5f)
            isKeygen -> -3.5f * (sinWave * 0.5f + 0.5f)
            else -> 0f
        }

        translate(left = offsetX, top = offsetY) {
            scale(scaleX = s, scaleY = s, pivot = Offset.Zero) {
                // 1. Celestial Halo (119.8, 93.6)
                scale(scaleX = haloScale, scaleY = haloScale, pivot = Offset(119.8f, 93.6f)) {
                    drawCircle(
                        color = haloColor,
                        radius = 78.9f,
                        center = Offset(119.8f, 93.6f)
                    )
                }
                if (isKeygen) {
                    rotate(degrees = if (reducedMotion) 0f else keygenRingAngle, pivot = Offset(119.8f, 93.6f)) {
                        drawCircle(
                            color = OwlyGuardianPaths.toeAmber,
                            radius = 85.5f,
                            center = Offset(119.8f, 93.6f),
                            style = KeygenRingStroke
                        )
                    }
                }
                if (isVerified) {
                    val vScale = 1f + 0.04f * (sinBreath * 0.5f + 0.5f)
                    val vAlpha = 0.78f - 0.42f * (sinBreath * 0.5f + 0.5f)
                    scale(scaleX = vScale, scaleY = vScale, pivot = Offset(119.8f, 93.6f)) {
                        drawCircle(
                            color = OwlyGuardianPaths.haloVerified.copy(alpha = vAlpha),
                            radius = 84f,
                            center = Offset(119.8f, 93.6f),
                            style = VerifiedRingStroke
                        )
                    }
                }

                // 2. Tail (120.0, 203.8)
                rotate(degrees = tailDeg, pivot = Offset(120f, 203.8f)) {
                    drawPath(OwlyGuardianPaths.tailInk, OwlyGuardianPaths.ink)
                    drawPath(OwlyGuardianPaths.tailFeather1, OwlyGuardianPaths.tail1)
                    drawPath(OwlyGuardianPaths.tailFeather2, OwlyGuardianPaths.tail2)
                    drawPath(OwlyGuardianPaths.tailFeather3, OwlyGuardianPaths.tail3)
                    drawPath(OwlyGuardianPaths.tailFeather4, OwlyGuardianPaths.tail4)
                    drawPath(OwlyGuardianPaths.tailFeather5, OwlyGuardianPaths.tail5)
                    drawPath(OwlyGuardianPaths.tailFeather6, OwlyGuardianPaths.tail6)
                }

                // 3. Static Grounded Perch
                drawPath(OwlyGuardianPaths.perchTop, OwlyGuardianPaths.perchColor)

                // 4. Main Owl Rig (120.0, 145.5)
                translate(top = rigBobY) {
                    // Torso
                    drawPath(OwlyGuardianPaths.torsoInk, OwlyGuardianPaths.ink)
                    drawPath(OwlyGuardianPaths.belly1, OwlyGuardianPaths.bellyAccent)
                    drawPath(OwlyGuardianPaths.belly2, OwlyGuardianPaths.bellyDark)
                    drawPath(OwlyGuardianPaths.belly3, OwlyGuardianPaths.bellyAccent)
                    drawPath(OwlyGuardianPaths.chestShield1, OwlyGuardianPaths.chestLower)
                    drawPath(OwlyGuardianPaths.chestShield2, OwlyGuardianPaths.chestUpper)

                    // Legs
                    scale(scaleX = 1f, scaleY = legScaleY, pivot = Offset(104.9f, 189.5f)) {
                        drawPath(OwlyGuardianPaths.toeLeft1Ink, OwlyGuardianPaths.ink)
                        drawPath(OwlyGuardianPaths.toeLeft1Fill, OwlyGuardianPaths.toeAmber)
                        drawPath(OwlyGuardianPaths.toeLeft2Ink, OwlyGuardianPaths.ink)
                        drawPath(OwlyGuardianPaths.toeLeft2Fill, OwlyGuardianPaths.toeAmber)
                        drawPath(OwlyGuardianPaths.toeLeft3Ink, OwlyGuardianPaths.ink)
                        drawPath(OwlyGuardianPaths.toeLeft3Fill, OwlyGuardianPaths.toeAmber)
                    }
                    scale(scaleX = 1f, scaleY = legScaleY, pivot = Offset(135.1f, 189.5f)) {
                        drawPath(OwlyGuardianPaths.toeRight1Ink, OwlyGuardianPaths.ink)
                        drawPath(OwlyGuardianPaths.toeRight1Fill, OwlyGuardianPaths.toeAmber)
                        drawPath(OwlyGuardianPaths.toeRight2Ink, OwlyGuardianPaths.ink)
                        drawPath(OwlyGuardianPaths.toeRight2Fill, OwlyGuardianPaths.toeAmber)
                        drawPath(OwlyGuardianPaths.toeRight3Ink, OwlyGuardianPaths.ink)
                        drawPath(OwlyGuardianPaths.toeRight3Fill, OwlyGuardianPaths.toeAmber)
                    }

                    // Left Wing Hierarchy
                    drawLeftWing(leftWingDeg, leftForearmDeg, leftHandDeg, leftBladeBase)

                    // Right Wing Hierarchy
                    drawRightWing(rightWingDeg, rightForearmDeg, rightHandDeg, rightBladeBase)

                    // Head Hierarchy (120.0, 99.5) — gentle polite dip while eyes are closed
                    translate(top = 3.0f * shyFraction) {
                    rotate(degrees = headDeg, pivot = Offset(120f, 99.5f)) {
                        drawPath(OwlyGuardianPaths.headBase, OwlyGuardianPaths.ink)

                        rotate(degrees = earLeftDeg, pivot = Offset(90f, 44f)) {
                            drawPath(OwlyGuardianPaths.earLeftFill, OwlyGuardianPaths.earBlue)
                        }
                        rotate(degrees = earRightDeg, pivot = Offset(150f, 44f)) {
                            drawPath(OwlyGuardianPaths.earRightFill, OwlyGuardianPaths.earBlue)
                        }

                        drawPath(OwlyGuardianPaths.faceDiscFill, OwlyGuardianPaths.faceWhite)

                        // Left Eye (101.2, 68.9)
                        drawPath(OwlyGuardianPaths.eyeLeftSocket, OwlyGuardianPaths.ink)
                        if (eyeCloseFraction < 0.96f) {
                            scale(scaleX = 1f, scaleY = blinkScaleY, pivot = Offset(101.2f, 68.9f)) {
                                drawPath(OwlyGuardianPaths.irisLeftMain, OwlyGuardianPaths.irisGold)
                                drawPath(OwlyGuardianPaths.irisLeftShade, OwlyGuardianPaths.irisShade)
                                drawPath(OwlyGuardianPaths.glintLeft, OwlyGuardianPaths.glintWhite)
                            }
                            drawPath(OwlyGuardianPaths.eyelidLeftInk, OwlyGuardianPaths.ink)
                        }
                        if (eyeCloseFraction > 0.04f) {
                            // Soft face-colored closed eyelid cover + clean peaceful curved lash line
                            drawPath(
                                OwlyGuardianPaths.eyeLeftSocket,
                                OwlyGuardianPaths.faceWhite.copy(alpha = eyeCloseFraction)
                            )
                            drawPath(
                                OwlyGuardianPaths.closedEyeLeft,
                                OwlyGuardianPaths.ink.copy(alpha = eyeCloseFraction),
                                style = ClosedEyeStroke
                            )
                        }

                        // Right Eye (139.1, 69.5)
                        drawPath(OwlyGuardianPaths.eyeRightSocket, OwlyGuardianPaths.ink)
                        if (eyeCloseFraction < 0.96f) {
                            scale(scaleX = 1f, scaleY = blinkScaleY, pivot = Offset(139.1f, 69.5f)) {
                                drawPath(OwlyGuardianPaths.irisRightMain, OwlyGuardianPaths.irisGold)
                                drawPath(OwlyGuardianPaths.irisRightShade1, OwlyGuardianPaths.irisShade)
                                drawPath(OwlyGuardianPaths.irisRightShade2, OwlyGuardianPaths.irisShade)
                                drawPath(OwlyGuardianPaths.glintRight, OwlyGuardianPaths.glintWhite)
                            }
                            drawPath(OwlyGuardianPaths.eyelidRightInk, OwlyGuardianPaths.ink)
                        }
                        if (eyeCloseFraction > 0.04f) {
                            drawPath(
                                OwlyGuardianPaths.eyeRightSocket,
                                OwlyGuardianPaths.faceWhite.copy(alpha = eyeCloseFraction)
                            )
                            drawPath(
                                OwlyGuardianPaths.closedEyeRight,
                                OwlyGuardianPaths.ink.copy(alpha = eyeCloseFraction),
                                style = ClosedEyeStroke
                            )
                        }

                        // Stealth Cyber-Visor Overlay
                        if (stealthFraction > 0.01f) {
                            val visorTop = 58f
                            val visorHeight = 20.5f
                            drawRoundRect(
                                color = Color(0xFF04101E).copy(alpha = 0.88f * stealthFraction),
                                topLeft = Offset(86f, visorTop),
                                size = Size(68f, visorHeight),
                                cornerRadius = CornerRadius(10f, 10f)
                            )
                            val sweepX = 86f + glintSweep * 68f
                            drawRoundRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        OwlyGuardianPaths.wingEdge.copy(alpha = 0.48f * stealthFraction),
                                        Color.Transparent
                                    ),
                                    start = Offset(sweepX - 16f, visorTop),
                                    end = Offset(sweepX + 16f, visorTop + visorHeight)
                                ),
                                topLeft = Offset(86f, visorTop),
                                size = Size(68f, visorHeight),
                                cornerRadius = CornerRadius(10f, 10f)
                            )
                            drawRoundRect(
                                color = OwlyGuardianPaths.wingEdge.copy(alpha = 0.72f * stealthFraction),
                                topLeft = Offset(86f, visorTop),
                                size = Size(68f, visorHeight),
                                cornerRadius = CornerRadius(10f, 10f),
                                style = Stroke(width = 1.6f)
                            )
                        }

                        // Beak (120.0, 76.6)
                        val lowerBeakDrop = if (isCurious) 0.7f * (sinBreath * 0.5f + 0.5f) else 0f
                        translate(top = lowerBeakDrop) {
                            drawPath(OwlyGuardianPaths.beakLowerFill, OwlyGuardianPaths.beakAmber)
                        }
                        drawPath(OwlyGuardianPaths.beakUpperFill, OwlyGuardianPaths.beakAmber)
                    }
                    }
                }

                // 5. Status Badges at (178, 152)
                if (badgeScale > 0.02f && (isVerified || isLocked)) {
                    translate(left = 178f, top = 152f) {
                        scale(scaleX = badgeScale, scaleY = badgeScale, pivot = Offset.Zero) {
                            val badgeFill = when {
                                isVerified -> OwlyGuardianPaths.haloVerified
                                isError -> OwlyGuardianPaths.haloLocked
                                else -> OwlyGuardianPaths.haloLockedNeutral
                            }
                            drawCircle(color = badgeFill, radius = 16f, center = Offset.Zero)
                            drawCircle(color = OwlyGuardianPaths.ink, radius = 16f, center = Offset.Zero, style = BadgeStroke)
                            if (isVerified) {
                                drawPath(OwlyGuardianPaths.verifiedCheck, Color.White, style = CheckStroke)
                            } else {
                                drawPath(OwlyGuardianPaths.lockedPadlock, Color.White, style = PadlockStroke)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawLeftWing(
    wingDeg: Float,
    forearmDeg: Float,
    handDeg: Float,
    bladeBaseDeg: Float
) {
    rotate(degrees = wingDeg, pivot = Offset(91.9f, 103.3f)) {
        rotate(degrees = forearmDeg, pivot = Offset(84.2f, 134.0f)) {
            drawPath(OwlyGuardianPaths.wingLeftForearmInk, OwlyGuardianPaths.ink)
            drawPath(OwlyGuardianPaths.wingLeftFill, OwlyGuardianPaths.wingFill)
            drawPath(OwlyGuardianPaths.wingLeftEdge, OwlyGuardianPaths.wingEdge)
            rotate(degrees = handDeg, pivot = Offset(90.0f, 145.5f)) {
                rotate(degrees = bladeBaseDeg, pivot = Offset(78.6f, 129.8f)) {
                    drawPath(OwlyGuardianPaths.wingLeftBlade1Ink, OwlyGuardianPaths.ink)
                    drawPath(OwlyGuardianPaths.wingLeftBlade1Fill, OwlyGuardianPaths.wingFill)
                }
                rotate(degrees = bladeBaseDeg * 0.8f, pivot = Offset(85.8f, 140.7f)) {
                    drawPath(OwlyGuardianPaths.wingLeftBlade2Ink, OwlyGuardianPaths.ink)
                    drawPath(OwlyGuardianPaths.wingLeftBlade2Fill, OwlyGuardianPaths.wingFillAlt)
                }
                rotate(degrees = bladeBaseDeg * 0.6f, pivot = Offset(94.9f, 143.0f)) {
                    drawPath(OwlyGuardianPaths.wingLeftBlade3Ink, OwlyGuardianPaths.ink)
                    drawPath(OwlyGuardianPaths.wingLeftBlade3Fill, OwlyGuardianPaths.wingFillAlt)
                }
            }
        }
    }
}

private fun DrawScope.drawRightWing(
    wingDeg: Float,
    forearmDeg: Float,
    handDeg: Float,
    bladeBaseDeg: Float
) {
    rotate(degrees = wingDeg, pivot = Offset(148.1f, 103.3f)) {
        rotate(degrees = forearmDeg, pivot = Offset(155.8f, 134.0f)) {
            drawPath(OwlyGuardianPaths.wingRightForearmInk, OwlyGuardianPaths.ink)
            drawPath(OwlyGuardianPaths.wingRightFill, OwlyGuardianPaths.wingFill)
            drawPath(OwlyGuardianPaths.wingRightEdge, OwlyGuardianPaths.wingEdge)
            rotate(degrees = handDeg, pivot = Offset(150.0f, 145.5f)) {
                rotate(degrees = bladeBaseDeg, pivot = Offset(161.5f, 129.8f)) {
                    drawPath(OwlyGuardianPaths.wingRightBlade1Ink, OwlyGuardianPaths.ink)
                    drawPath(OwlyGuardianPaths.wingRightBlade1Fill, OwlyGuardianPaths.wingFill)
                }
                rotate(degrees = bladeBaseDeg * 0.7f, pivot = Offset(154.5f, 140.7f)) {
                    drawPath(OwlyGuardianPaths.wingRightBlade2Ink, OwlyGuardianPaths.ink)
                    drawPath(OwlyGuardianPaths.wingRightBlade2Fill, OwlyGuardianPaths.wingFillAlt)
                }
                rotate(degrees = bladeBaseDeg * 0.5f, pivot = Offset(145.5f, 143.2f)) {
                    drawPath(OwlyGuardianPaths.wingRightBlade3Ink, OwlyGuardianPaths.ink)
                    drawPath(OwlyGuardianPaths.wingRightBlade3Fill, OwlyGuardianPaths.wingFillAlt)
                }
            }
        }
    }
}

/**
 * Compact living Guardian Owly emblem for the Home screen top bar, reacting calmly to
 * live Tor/Relay status with a color-coded halo, subtle blink, and breathing pulse.
 */
@Composable
fun OwlyStatusEmblem(
    relayStatus: RelayStatus,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val palette = GhostTheme.colors
    val reducedMotion = rememberReducedMotion()
    val haloTarget = when (relayStatus) {
        RelayStatus.CONNECTED -> palette.connected
        RelayStatus.BUILDING_CIRCUIT -> palette.connecting
        else -> palette.error
    }
    val haloColor by animateColorAsState(
        targetValue = haloTarget,
        animationSpec = tween(320),
        label = "OwlyEmblemHalo"
    )
    var isBlinking by remember { mutableStateOf(false) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        while (true) {
            delay(4600L)
            isBlinking = true
            delay(110L)
            isBlinking = false
        }
    }
    val eyeScaleY by animateFloatAsState(
        targetValue = if (isBlinking) 0.15f else 1f,
        animationSpec = tween(75),
        label = "OwlyEmblemBlink"
    )

    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 64f
        scale(scaleX = s, scaleY = s, pivot = Offset.Zero) {
            drawCircle(color = haloColor, radius = 29f, center = Offset(32f, 32f))
            drawPath(OwlyGuardianPaths.miniBody, OwlyGuardianPaths.ink)
            drawPath(OwlyGuardianPaths.miniFace, OwlyGuardianPaths.faceWhite)
            scale(scaleX = 1f, scaleY = eyeScaleY, pivot = Offset(32f, 30f)) {
                drawCircle(OwlyGuardianPaths.irisGold, radius = 3.5f, center = Offset(26.5f, 30f))
                drawCircle(OwlyGuardianPaths.irisGold, radius = 3.5f, center = Offset(37.5f, 30f))
                drawCircle(OwlyGuardianPaths.ink, radius = 1.6f, center = Offset(26.5f, 30f))
                drawCircle(OwlyGuardianPaths.ink, radius = 1.6f, center = Offset(37.5f, 30f))
            }
            drawPath(OwlyGuardianPaths.miniBeak, OwlyGuardianPaths.beakAmber)
        }
    }
}
