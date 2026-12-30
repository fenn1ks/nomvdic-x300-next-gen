package local.x300.screen;

import android.graphics.SurfaceTexture;
import android.opengl.*;
import android.os.*;
import android.view.Surface;
import java.nio.*;
import java.util.concurrent.CountDownLatch;

/** Draws decoded frames through a texture, with the right proportions. Has its own thread. */
final class Gl {
  private static final String V = "attribute vec2 p;attribute vec2 t;uniform mat4 m;varying vec2 v;void main(){gl_Position=vec4(p,0.,1.);v=(m*vec4(t,0.,1.)).xy;}";
  private static final String F = "#extension GL_OES_EGL_image_external : require\nprecision mediump float;varying vec2 v;uniform samplerExternalOES s;void main(){gl_FragColor=texture2D(s,v);}";
  private final HandlerThread thread = new HandlerThread("screen-gl", android.os.Process.THREAD_PRIORITY_DISPLAY); private final Handler on;
  private EGLDisplay display; private EGLContext context; private EGLSurface window; private SurfaceTexture texture; private final float[] m = new float[16]; private int um; private volatile int w = 16, h = 9; private Throwable error;
  Surface input;

  Gl(final Surface out) {
    thread.start(); on = new Handler(thread.getLooper()); final CountDownLatch ready = new CountDownLatch(1);
    on.post(() -> { try { open(out); } catch (Throwable t) { error = t; } ready.countDown(); });
    try { ready.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    if (error != null) { close(); throw new IllegalStateException("gl", error); }
  }
  void size(int w, int h) { this.w = w; this.h = h; texture.setDefaultBufferSize(w, h); }
  void close() {
    on.post(() -> {
      if (input != null) input.release(); if (texture != null) texture.release();
      if (display != null) { EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); if (window != null) EGL14.eglDestroySurface(display, window); if (context != null) EGL14.eglDestroyContext(display, context); EGL14.eglReleaseThread(); }
    });
    thread.quitSafely(); try { thread.join(1500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
  }

  private void open(Surface out) {
    display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); int[] v = new int[2]; EGL14.eglInitialize(display, v, 0, v, 1);
    EGLConfig[] c = new EGLConfig[1]; EGL14.eglChooseConfig(display, new int[]{EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_NONE}, 0, c, 0, 1, v, 0);
    context = EGL14.eglCreateContext(display, c[0], EGL14.EGL_NO_CONTEXT, new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
    window = EGL14.eglCreateWindowSurface(display, c[0], out, new int[]{EGL14.EGL_NONE}, 0);
    if (!EGL14.eglMakeCurrent(display, window, window, context)) throw new IllegalStateException("eglMakeCurrent " + EGL14.eglGetError());
    int p = GLES20.glCreateProgram(); GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, V)); GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, F)); GLES20.glLinkProgram(p); GLES20.glUseProgram(p);
    um = GLES20.glGetUniformLocation(p, "m"); array(GLES20.glGetAttribLocation(p, "p"), -1, -1, 1, -1, -1, 1, 1, 1); array(GLES20.glGetAttribLocation(p, "t"), 0, 0, 1, 0, 0, 1, 1, 1);
    int[] t = new int[1]; GLES20.glGenTextures(1, t, 0); int e = GLES11Ext.GL_TEXTURE_EXTERNAL_OES; GLES20.glBindTexture(e, t[0]);
    GLES20.glTexParameteri(e, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR); GLES20.glTexParameteri(e, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR); GLES20.glTexParameteri(e, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE); GLES20.glTexParameteri(e, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
    texture = new SurfaceTexture(t[0]); texture.setOnFrameAvailableListener(x -> draw(), on); input = new Surface(texture);
  }
  private static int shader(int type, String s) { int i = GLES20.glCreateShader(type); GLES20.glShaderSource(i, s); GLES20.glCompileShader(i); int[] ok = new int[1]; GLES20.glGetShaderiv(i, GLES20.GL_COMPILE_STATUS, ok, 0); if (ok[0] == 0) throw new IllegalStateException(GLES20.glGetShaderInfoLog(i)); return i; }
  private static void array(int at, float... f) { FloatBuffer b = ByteBuffer.allocateDirect(f.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); b.put(f).position(0); GLES20.glEnableVertexAttribArray(at); GLES20.glVertexAttribPointer(at, 2, GLES20.GL_FLOAT, false, 0, b); }
  private void draw() {
    if (texture == null) return; texture.updateTexImage(); texture.getTransformMatrix(m);
    int[] v = new int[2]; EGL14.eglQuerySurface(display, window, EGL14.EGL_WIDTH, v, 0); EGL14.eglQuerySurface(display, window, EGL14.EGL_HEIGHT, v, 1); int[] r = Video.fit(w, h, v[0], v[1]);
    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT); GLES20.glViewport((v[0] - r[0]) / 2, (v[1] - r[1]) / 2, r[0], r[1]); GLES20.glUniformMatrix4fv(um, 1, false, m, 0); GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4); EGL14.eglSwapBuffers(display, window);
  }
}
