package app.epicreplay.core.signals

import java.io.DataInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * T430: the Kotlin S1 scan on the grey frames and the audio that the PC's scan read from a real clip (`pc/tools/s1_dump.py CLIP DIR`), set beside the PC's curves and candidates.
 * Runs only with `EPIC_S1_DUMP=DIR` in the environment; it asserts nothing, it prints (and `S1RealClipTest.kt` is the instrument that found where the two scans differ).
 */
class S1RealClipTest {
    private fun frames(f: File): Triple<Int, Int, List<Gray>> {
        DataInputStream(f.inputStream().buffered()).use { s ->
            val head = ByteArray(12).also { s.readFully(it) }
            val b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
            val w = b.int; val h = b.int; val n = b.int
            return Triple(w, h, List(n) { Gray(w, h, ByteArray(w * h).also { s.readFully(it) }) })
        }
    }

    private fun corr(a: DoubleArray, b: DoubleArray): Double {
        val ma = a.average(); val mb = b.average()
        var sab = 0.0; var saa = 0.0; var sbb = 0.0
        for (i in a.indices) { sab += (a[i] - ma) * (b[i] - mb); saa += (a[i] - ma) * (a[i] - ma); sbb += (b[i] - mb) * (b[i] - mb) }
        return sab / Math.sqrt(saa * sbb + 1e-12)
    }

    @Test
    fun theScanOfRealClipsBesideThePcs() {
        val root = System.getenv("EPIC_S1_DUMP")?.let { File(it) } ?: return
        val dirs = if (File(root, "meta.json").isFile) listOf(root) else root.listFiles { f -> File(f, "meta.json").isFile }!!.sortedBy { it.name }
        var near = 0; var total = 0
        for (d in dirs) { val (n, t) = one(d); near += n; total += t }
        println("S1 TOTAL the PC's top-5 frames the Kotlin top-5 has within 8 frames: $near of $total over ${dirs.size} clips")
    }

    private fun one(dir: File): Pair<Int, Int> {
        val meta = Json.parseToJsonElement(File(dir, "meta.json").readText()).jsonObject
        val py = Json.parseToJsonElement(File(dir, "py.json").readText()).jsonObject
        val fps = meta.getValue("fps").jsonPrimitive.double; val offset = meta.getValue("offset").jsonPrimitive.double
        val (w, h, grays) = frames(File(dir, "frames.raw"))
        val raw = File(dir, "audio.f32").readBytes()
        val y = FloatArray(raw.size / 4).also { ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(it) }
        val t0 = System.nanoTime()
        val c = Motion.curves(grays.asSequence())
        val secs = (System.nanoTime() - t0) / 1e9
        val pc = py.getValue("curves").jsonObject
        fun arr(k: String) = pc.getValue(k).jsonArray.map { it.jsonPrimitive.double }.toDoubleArray()
        println("S1 ${w}x$h ${grays.size} frames at $fps, audio ${y.size} samples, curves in ${"%.1f".format(secs)} s")
        for ((name, kt) in listOf("flow" to c.flow, "change" to c.change, "camera" to c.camera, "share" to c.share)) {
            val p = arr(name)
            println("  %-7s kotlin mean %.3f max %.3f median %.3f | pc mean %.3f max %.3f median %.3f | correlation %.3f".format(name, kt.average(), kt.max(), Peaks.median(kt), p.average(), p.max(), Peaks.median(p), corr(kt, p)))
        }
        val s = SignalScan.scan(grays.asSequence(), fps, y, offset, 5)
        println("  kotlin candidates: " + s.candidates.joinToString(" ") { "${it.frame}(${it.score}, motion ${it.motionZ})" } + " | cuts ${s.cuts}")
        println("  pc candidates: " + py.getValue("result").jsonObject.getValue("candidates").jsonArray.joinToString(" ") { val o = it.jsonObject; "${o.getValue("frame")}(${o.getValue("score")})" })
        File(dir, "kotlin_curves.csv").writeText("flow,change,camera,share\n" + c.flow.indices.joinToString("\n") { "${c.flow[it]},${c.change[it]},${c.camera[it]},${c.share[it]}" })
        val pcFrames = py.getValue("result").jsonObject.getValue("candidates").jsonArray.map { it.jsonObject.getValue("frame").jsonPrimitive.content.toInt() }
        val near = pcFrames.count { p -> s.candidates.any { Math.abs(it.frame - p) <= 8 } }
        println("  ${dir.name}: $near of ${pcFrames.size} of the PC's frames are in the Kotlin top 5")
        System.getenv("EPIC_S1_LABELS")?.let { l ->
            val f = File(l, dir.name.replace('_', ' ') + ".json").takeIf { it.isFile } ?: File(l, dir.name + ".json")
            if (f.isFile) {
                val t = Json.parseToJsonElement(f.readText()).jsonObject.getValue("climax_t").jsonPrimitive.double
                val label = Math.round(t * fps).toInt()
                println("  ${dir.name} LABEL frame $label: kotlin top 5 has one within 8 frames: ${s.candidates.any { Math.abs(it.frame - label) <= 8 }}, pc: ${pcFrames.any { Math.abs(it - label) <= 8 }}")
            }
        }
        return near to pcFrames.size
    }
}
