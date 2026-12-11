package com.example.motivational.qoutes.share

import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import android.util.Log
import android.view.Surface
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** How each layer of the card stands at one moment of the film. Plain numbers, so it can be tested. */
object CardMotion {
    const val SECONDS = 7
    const val FPS = 30
    const val FRAMES = SECONDS * FPS

    /** [alpha] 0..1, [scale] 1 is full size, [lower] is how far below its place, in card heights. */
    data class Pose(val alpha: Float, val scale: Float, val lower: Float)

    fun pose(layer: CardRenderer.Layer, seconds: Float): Pose = when (layer) {
        // A slow push in, so the picture never stands still.
        CardRenderer.Layer.BACKDROP -> Pose(1f, 1f + 0.06f * (seconds / SECONDS), 0f)
        CardRenderer.Layer.QUOTE -> settle(seconds, start = 0.15f, length = 1.4f, from = 0.5f)
        CardRenderer.Layer.AUTHOR -> settle(seconds, start = 0.9f, length = 1.3f, from = 0.35f)
    }

    /**
     * Comes forward, rises and brightens. Nothing starts invisible: chat apps and galleries use the
     * very first frame as the picture of the film, and that has to show the words.
     */
    private fun settle(seconds: Float, start: Float, length: Float, from: Float): Pose {
        val t = ((seconds - start) / length).coerceIn(0f, 1f)
        val eased = 1f - (1f - t) * (1f - t) * (1f - t)
        return Pose(from + (1f - from) * eased, 0.94f + 0.06f * eased, 0.03f * (1f - eased))
    }
}

/** Turns the layers of a card into a short H.264 film. Takes a few seconds; call off the main thread. */
object CardVideo {
    const val MIME = "video/mp4"
    private const val TAG = "CardVideo"
    private const val WAIT_US = 10_000L
    private const val END_WAITS = 500

    /** The second is for phones whose encoder cannot do the first. */
    private val sizes = listOf(1080 to 1920, 720 to 1280)

    /**
     * @param keepGoing asked before every frame; false stops and leaves no file behind
     * @throws IOException when this phone cannot make the film at all
     */
    @Throws(IOException::class)
    fun encode(layers: List<Bitmap>, target: File, keepGoing: () -> Boolean) {
        var problem: Exception? = null
        for ((width, height) in sizes) {
            try {
                encode(layers, target, width, height, keepGoing)
                return
            } catch (e: RuntimeException) {
                // MediaCodec reports everything it does not like this way.
                Log.w(TAG, "No film at $width x $height", e)
                target.delete()
                problem = e
            } catch (e: IOException) {
                target.delete()
                throw e
            }
        }
        throw IOException("This phone could not make the film", problem)
    }

    private fun encode(layers: List<Bitmap>, target: File, width: Int, height: Int, keepGoing: () -> Boolean) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, width * height * 4)
            setInteger(MediaFormat.KEY_FRAME_RATE, CardMotion.FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var input: Surface? = null
        var stage: Stage? = null
        var started = false
        val film = Film(codec, target)
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            input = codec.createInputSurface()
            codec.start()
            started = true
            stage = Stage(input, width, height, layers)
            for (frame in 0 until CardMotion.FRAMES) {
                if (!keepGoing()) throw IOException("Stopped")
                stage.draw(frame.toFloat() / CardMotion.FPS)
                stage.show(frame * 1_000_000_000L / CardMotion.FPS)
                film.collect(end = false)
            }
            codec.signalEndOfInputStream()
            film.collect(end = true)
        } finally {
            stage?.release()
            if (started) runCatching { codec.stop() }
            codec.release()
            input?.release()
            film.close()
        }
    }

    /** Takes finished frames out of the encoder and into the file. */
    private class Film(private val codec: MediaCodec, target: File) {
        private val muxer = MediaMuxer(target.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        private val info = MediaCodec.BufferInfo()
        private var track = -1

        fun collect(end: Boolean) {
            var waits = 0
            while (true) {
                val index = codec.dequeueOutputBuffer(info, WAIT_US)
                if (index == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (!end) return
                    check(++waits < END_WAITS) { "The encoder never finished" }
                } else if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                } else if (index >= 0) {
                    val isSetUp = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    val data = codec.getOutputBuffer(index)
                    if (data != null && info.size > 0 && !isSetUp) muxer.writeSampleData(track, data, info)
                    codec.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }

        fun close() {
            if (track >= 0) runCatching { muxer.stop() }
            muxer.release()
        }
    }

    /** Draws the layers with OpenGL onto the encoder's surface, with the exact time of each frame. */
    private class Stage(input: Surface, width: Int, height: Int, layers: List<Bitmap>) {
        private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private val context: EGLContext
        private val surface: EGLSurface
        private val program: Int
        private val textures = IntArray(layers.size)
        private val matrix = FloatArray(16)

        init {
            val version = IntArray(2)
            check(EGL14.eglInitialize(display, version, 0, version, 1)) { "No EGL" }
            val wanted = intArrayOf(
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL_RECORDABLE, 1, EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val found = IntArray(1)
            check(EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, found, 0) && found[0] > 0) { "No EGL config" }
            context = EGL14.eglCreateContext(
                display, configs[0], EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
            )
            surface = EGL14.eglCreateWindowSurface(display, configs[0], input, intArrayOf(EGL14.EGL_NONE), 0)
            check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "No EGL surface" }

            program = link(VERTEX, FRAGMENT)
            GLES20.glUseProgram(program)
            GLES20.glViewport(0, 0, width, height)
            GLES20.glEnable(GLES20.GL_BLEND)
            // Bitmaps come with their colours already multiplied by alpha.
            GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glGenTextures(textures.size, textures, 0)
            layers.forEachIndexed { i, bitmap ->
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[i])
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            }
            val position = GLES20.glGetAttribLocation(program, "position")
            GLES20.glEnableVertexAttribArray(position)
            GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, CORNERS)
        }

        fun draw(seconds: Float) {
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            val matrixAt = GLES20.glGetUniformLocation(program, "matrix")
            val alphaAt = GLES20.glGetUniformLocation(program, "alpha")
            CardRenderer.Layer.entries.forEachIndexed { i, layer ->
                val pose = CardMotion.pose(layer, seconds)
                Matrix.setIdentityM(matrix, 0)
                // The screen of OpenGL is two high, with up being positive.
                Matrix.translateM(matrix, 0, 0f, -2f * pose.lower, 0f)
                Matrix.scaleM(matrix, 0, pose.scale, pose.scale, 1f)
                GLES20.glUniformMatrix4fv(matrixAt, 1, false, matrix, 0)
                GLES20.glUniform1f(alphaAt, pose.alpha)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[i])
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            }
            check(GLES20.glGetError() == GLES20.GL_NO_ERROR) { "OpenGL failed" }
        }

        fun show(nanos: Long) {
            EGLExt.eglPresentationTimeANDROID(display, surface, nanos)
            check(EGL14.eglSwapBuffers(display, surface)) { "The encoder took no frame" }
        }

        fun release() {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, context)
            EGL14.eglReleaseThread()
            EGL14.eglTerminate(display)
        }

        private fun link(vertex: String, fragment: String): Int {
            fun compile(type: Int, source: String) = GLES20.glCreateShader(type).also {
                GLES20.glShaderSource(it, source)
                GLES20.glCompileShader(it)
            }
            val made = GLES20.glCreateProgram()
            GLES20.glAttachShader(made, compile(GLES20.GL_VERTEX_SHADER, vertex))
            GLES20.glAttachShader(made, compile(GLES20.GL_FRAGMENT_SHADER, fragment))
            GLES20.glLinkProgram(made)
            val ok = IntArray(1)
            GLES20.glGetProgramiv(made, GLES20.GL_LINK_STATUS, ok, 0)
            check(ok[0] == GLES20.GL_TRUE) { "Shader: ${GLES20.glGetProgramInfoLog(made)}" }
            return made
        }

        private companion object {
            /** EGL_RECORDABLE_ANDROID: the surface belongs to a video encoder. */
            const val EGL_RECORDABLE = 0x3142

            val CORNERS = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
                .apply { put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0) }

            const val VERTEX = """
                attribute vec2 position;
                uniform mat4 matrix;
                varying vec2 at;
                void main() {
                    gl_Position = matrix * vec4(position, 0.0, 1.0);
                    at = vec2(position.x + 1.0, 1.0 - position.y) / 2.0;
                }
            """

            const val FRAGMENT = """
                precision mediump float;
                uniform sampler2D picture;
                uniform float alpha;
                varying vec2 at;
                void main() { gl_FragColor = texture2D(picture, at) * alpha; }
            """
        }
    }
}
