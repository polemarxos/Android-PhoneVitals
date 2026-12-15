package com.polemarxos.phonevitals.bench

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A small off-screen OpenGL ES 2 context: GPU names and the GPU benchmark. Use it from one thread. */
class Gl private constructor(private val dpy: EGLDisplay, private val ctx: EGLContext, private val surf: EGLSurface) {

    data class Info(val renderer: String, val vendor: String, val version: String)

    fun release() {
        EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(dpy, surf)
        EGL14.eglDestroyContext(dpy, ctx)
        EGL14.eglTerminate(dpy)
    }

    companion object {
        const val W = 1920
        const val H = 1080

        fun open(): Gl? {
            val dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (dpy == EGL14.EGL_NO_DISPLAY) return null
            val ver = IntArray(2)
            if (!EGL14.eglInitialize(dpy, ver, 0, ver, 1)) return null
            val attrs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val n = IntArray(1)
            if (!EGL14.eglChooseConfig(dpy, attrs, 0, configs, 0, 1, n, 0) || n[0] == 0) { EGL14.eglTerminate(dpy); return null }
            val ctx = EGL14.eglCreateContext(dpy, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            if (ctx == EGL14.EGL_NO_CONTEXT) { EGL14.eglTerminate(dpy); return null }
            val surf = EGL14.eglCreatePbufferSurface(dpy, configs[0], intArrayOf(EGL14.EGL_WIDTH, W, EGL14.EGL_HEIGHT, H, EGL14.EGL_NONE), 0)
            if (surf == EGL14.EGL_NO_SURFACE) { EGL14.eglDestroyContext(dpy, ctx); EGL14.eglTerminate(dpy); return null }
            if (!EGL14.eglMakeCurrent(dpy, surf, surf, ctx)) { EGL14.eglDestroySurface(dpy, surf); EGL14.eglDestroyContext(dpy, ctx); EGL14.eglTerminate(dpy); return null }
            return Gl(dpy, ctx, surf)
        }

        fun info(): Info? {
            val gl = try { open() } catch (_: Throwable) { null } ?: return null
            return try {
                Info(GLES20.glGetString(GLES20.GL_RENDERER) ?: "–", GLES20.glGetString(GLES20.GL_VENDOR) ?: "–", GLES20.glGetString(GLES20.GL_VERSION) ?: "–")
            } finally { gl.release() }
        }

        private const val VS = "attribute vec2 p; varying vec2 v; void main(){ v = p*0.5+0.5; gl_Position = vec4(p,0.0,1.0); }"

        /** Heavy per-pixel math: a fractal with trigonometry, 48 steps for every pixel of a 1080p frame. */
        private const val FS = """precision highp float; varying vec2 v; uniform float u;
void main(){
  vec2 c = (v - 0.5) * vec2(3.2, 1.8) + vec2(-0.5 + 0.05*sin(u), 0.0);
  vec2 z = vec2(0.0); float a = 0.0;
  for (int i = 0; i < 48; i++) {
    z = vec2(z.x*z.x - z.y*z.y, 2.0*z.x*z.y) + c;
    z = clamp(z, -4.0, 4.0);
    a += sin(z.x * 3.0 + u) * cos(z.y * 2.0 - u) * 0.02;
  }
  gl_FragColor = vec4(fract(a), fract(a*1.7), fract(length(z)*0.25), 1.0);
}"""

        private fun shader(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type)
            GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
            val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) throw RuntimeException("Shader: " + GLES20.glGetShaderInfoLog(s))
            return s
        }

        /** Frames per second for the shader above at 1920×1080, over [seconds]. Null if OpenGL is not available. */
        fun benchmark(seconds: Double, cancelled: () -> Boolean, progress: (Float) -> Unit): Double? {
            val gl = try { open() } catch (_: Throwable) { null } ?: return null
            try {
                val prog = GLES20.glCreateProgram()
                GLES20.glAttachShader(prog, shader(GLES20.GL_VERTEX_SHADER, VS))
                GLES20.glAttachShader(prog, shader(GLES20.GL_FRAGMENT_SHADER, FS))
                GLES20.glBindAttribLocation(prog, 0, "p")
                GLES20.glLinkProgram(prog)
                GLES20.glUseProgram(prog)
                val quad = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
                    .put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).also { it.position(0) }
                GLES20.glEnableVertexAttribArray(0)
                GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, quad)
                GLES20.glViewport(0, 0, W, H)
                val u = GLES20.glGetUniformLocation(prog, "u")
                // Warm-up
                repeat(3) { GLES20.glUniform1f(u, it.toFloat()); GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4) }
                GLES20.glFinish()
                val start = System.nanoTime()
                val end = start + (seconds * 1e9).toLong()
                var frames = 0
                while (System.nanoTime() < end && !cancelled()) {
                    GLES20.glUniform1f(u, frames * 0.01f)
                    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                    GLES20.glFinish()
                    frames++
                    progress(((System.nanoTime() - start) / (seconds * 1e9)).toFloat().coerceIn(0f, 1f))
                }
                val secs = (System.nanoTime() - start) / 1e9
                return if (secs > 0) frames / secs else null
            } catch (_: Throwable) {
                return null
            } finally {
                gl.release()
            }
        }
    }
}
