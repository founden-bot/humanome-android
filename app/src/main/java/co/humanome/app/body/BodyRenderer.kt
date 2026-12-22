package co.humanome.app.body

import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/** One picture to draw: the body, the camera, the part of the surface it fills (left, bottom, width, height) and the ground. */
class Frame(val painting: Painting, val viewProjection: FloatArray, val eye: Vec, val right: Vec, val up: Vec, val rect: IntArray, val ground: Int)

/**
 * Draws the body with OpenGL ES 3. Each layer is one pair of buffers; what a part looks like is read from a small texture by
 * the part's number, so lighting or fading a part changes four bytes and no geometry.
 */
class BodyRenderer : GLSurfaceView.Renderer {
    @Volatile
    var frame: Frame? = null

    private class Uploaded(val vao: Int)

    private val layers = HashMap<String, Uploaded>()
    private var solid = 0
    private var ghost = 0
    private var skin = 0
    private var dot = 0
    private var looks = 0
    private var painted: ByteArray? = null
    private var dotVao = 0
    private var dotBuffer = 0
    private var height = 1

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // A new surface may be a new context: nothing made before exists in it.
        layers.clear()
        painted = null
        solid = program(BODY_VERTEX, SOLID)
        ghost = program(BODY_VERTEX, GHOST)
        skin = program(BODY_VERTEX, SKIN)
        dot = program(DOT_VERTEX, DOT)
        val made = IntArray(1)
        glGenTextures(1, made, 0)
        looks = made[0]
        glBindTexture(GL_TEXTURE_2D, looks)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        glGenVertexArrays(1, made, 0)
        dotVao = made[0]
        glGenBuffers(1, made, 0)
        dotBuffer = made[0]
        glBindVertexArray(dotVao)
        glBindBuffer(GL_ARRAY_BUFFER, dotBuffer)
        val corners: FloatBuffer = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer()
        corners.put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).position(0)
        glBufferData(GL_ARRAY_BUFFER, 32, corners, GL_STATIC_DRAW)
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, 0)
        glBindVertexArray(0)
        glEnable(GL_DEPTH_TEST)
        glEnable(GL_CULL_FACE)
        glCullFace(GL_BACK)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        this.height = height
    }

    override fun onDrawFrame(gl: GL10?) {
        val f = frame
        val ground = f?.ground ?: 0
        glDisable(GL_SCISSOR_TEST)
        glDepthMask(true)
        glClearColor((ground shr 16 and 255) / 255f, (ground shr 8 and 255) / 255f, (ground and 255) / 255f, 1f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        if (f == null) return
        glViewport(f.rect[0], f.rect[1], f.rect[2], f.rect[3])
        glActiveTexture(GL_TEXTURE0)
        glBindTexture(GL_TEXTURE_2D, looks)
        if (painted !== f.painting.looks) {
            painted = f.painting.looks
            val bytes = ByteBuffer.allocateDirect(f.painting.looks.size).put(f.painting.looks)
            bytes.position(0)
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, BodyScene.LOOK_WIDTH, f.painting.looks.size / 4 / BodyScene.LOOK_WIDTH, 0, GL_RGBA, GL_UNSIGNED_BYTE, bytes)
        }
        glDisable(GL_BLEND)
        pass(solid, f) { it.solid }
        glEnable(GL_BLEND)
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        glDepthMask(false)
        pass(ghost, f) { it.ghost }
        pass(skin, f) { it.skin }
        f.painting.pins?.let { pins(it, f) }
        glBindVertexArray(0)
        glDepthMask(true)
    }

    private inline fun pass(program: Int, f: Frame, runs: (LayerDraw) -> IntArray) {
        if (f.painting.layers.all { runs(it).isEmpty() }) return
        glUseProgram(program)
        glUniformMatrix4fv(glGetUniformLocation(program, "uView"), 1, false, f.viewProjection, 0)
        glUniform3f(glGetUniformLocation(program, "uEye"), f.eye.x, f.eye.y, f.eye.z)
        glUniform1i(glGetUniformLocation(program, "uLooks"), 0)
        for (layer in f.painting.layers) {
            val r = runs(layer)
            if (r.isEmpty()) continue
            val m = layer.mesh
            glUniform3f(glGetUniformLocation(program, "uLo"), m.lo[0], m.lo[1], m.lo[2])
            glUniform3f(glGetUniformLocation(program, "uSize"), m.size[0], m.size[1], m.size[2])
            glUniform1f(glGetUniformLocation(program, "uRough"), if (m.id == "cardiovascular") 0.34f else if (m.id == "skeleton") 0.62f else 0.5f)
            glBindVertexArray(layers.getOrPut(m.id) { upload(m) }.vao)
            for (i in r.indices step 2) glDrawElements(GL_TRIANGLES, r[i + 1], GL_UNSIGNED_INT, r[i] * 4)
        }
    }

    private fun upload(m: SystemMesh): Uploaded {
        val made = IntArray(3)
        glGenVertexArrays(1, made, 0)
        glGenBuffers(2, made, 1)
        glBindVertexArray(made[0])
        glBindBuffer(GL_ARRAY_BUFFER, made[1])
        glBufferData(GL_ARRAY_BUFFER, m.vertexCount * SystemMesh.STRIDE, m.vertices.duplicate(), GL_STATIC_DRAW)
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, made[2])
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, m.indexCount * 4, m.indices.duplicate(), GL_STATIC_DRAW)
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 3, GL_UNSIGNED_SHORT, true, SystemMesh.STRIDE, 0)
        glEnableVertexAttribArray(1)
        glVertexAttribIPointer(1, 1, GL_UNSIGNED_SHORT, SystemMesh.STRIDE, 6)
        glEnableVertexAttribArray(2)
        glVertexAttribPointer(2, 3, GL_BYTE, true, SystemMesh.STRIDE, 8)
        return Uploaded(made[0])
    }

    private fun pins(p: Pins, f: Frame) {
        glUseProgram(dot)
        glDisable(GL_DEPTH_TEST)
        glDisable(GL_CULL_FACE)
        glBindVertexArray(dotVao)
        glUniformMatrix4fv(glGetUniformLocation(dot, "uView"), 1, false, f.viewProjection, 0)
        glUniform3f(glGetUniformLocation(dot, "uRight"), f.right.x, f.right.y, f.right.z)
        glUniform3f(glGetUniformLocation(dot, "uUp"), f.up.x, f.up.y, f.up.z)
        glUniform3f(glGetUniformLocation(dot, "uColor"), (p.color shr 16 and 255) / 255f, (p.color shr 8 and 255) / 255f, (p.color and 255) / 255f)
        for (at in p.at) {
            glUniform3f(glGetUniformLocation(dot, "uAt"), at.x, at.y, at.z)
            glUniform1f(glGetUniformLocation(dot, "uSize"), p.size * 2.3f)
            glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
        }
        glEnable(GL_CULL_FACE)
        glEnable(GL_DEPTH_TEST)
    }

    private fun program(vertex: String, fragment: String): Int {
        fun shader(kind: Int, source: String): Int {
            val s = glCreateShader(kind)
            glShaderSource(s, source)
            glCompileShader(s)
            val ok = IntArray(1)
            glGetShaderiv(s, GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) Log.e("Body", "shader: ${glGetShaderInfoLog(s)}")
            return s
        }
        val p = glCreateProgram()
        glAttachShader(p, shader(GL_VERTEX_SHADER, vertex))
        glAttachShader(p, shader(GL_FRAGMENT_SHADER, fragment))
        glLinkProgram(p)
        val ok = IntArray(1)
        glGetProgramiv(p, GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) Log.e("Body", "program: ${glGetProgramInfoLog(p)}")
        return p
    }

    private companion object {
        const val BODY_VERTEX = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aAt;
layout(location = 1) in uint aPart;
layout(location = 2) in vec3 aNormal;
uniform mat4 uView;
uniform vec3 uLo;
uniform vec3 uSize;
uniform highp sampler2D uLooks;
out vec3 vAt;
out vec3 vNormal;
flat out vec4 vLook;
void main() {
  vAt = uLo + aAt * uSize;
  vNormal = aNormal;
  int i = int(aPart);
  vLook = texelFetch(uLooks, ivec2(i & 63, i >> 6), 0);
  gl_Position = uView * vec4(vAt, 1.0);
}
"""

        /** The iPhone app's light: five lamps and a soft studio around the body, bright above and in front, dim below. */
        const val LIGHT = """
const vec3 LAMP[5] = vec3[5](vec3(0.4460, 0.6690, 0.5946), vec3(-0.8729, 0.4364, -0.2182), vec3(-0.3293, -0.7683, 0.5488), vec3(-0.3621, 0.4527, -0.8148), vec3(0.3621, 0.4527, -0.8148));
const vec3 GLOW[5] = vec3[5](vec3(0.760, 0.703, 0.651), vec3(0.168, 0.184, 0.220), vec3(0.150, 0.118, 0.101), vec3(0.445, 0.470, 0.520), vec3(0.380, 0.341, 0.310));
vec3 linear(vec3 c) { return pow(c, vec3(2.2)); }
vec3 shown(vec3 c) { return pow(clamp(c, 0.0, 1.0), vec3(1.0 / 2.2)); }
float studio(vec3 d) {
  float up = 0.5 + asin(clamp(d.y, -1.0, 1.0)) / 3.14159;
  float front = 0.5 + 0.5 * d.z / max(0.001, length(d.xz));
  float v = 0.30 + 0.50 * up * up + 0.14 * front * up;
  return pow(v, 2.2);
}
float around(vec3 n) {
  float v = 0.30 + 0.5 * (0.28 + 0.27 * n.y + 0.05 * n.y * n.y) + 0.14 * (0.5 + 0.35 * n.z) * (0.5 + 0.27 * n.y);
  return pow(v, 2.2);
}
"""

        const val SOLID = """#version 300 es
precision highp float;
in vec3 vAt;
in vec3 vNormal;
flat in vec4 vLook;
uniform vec3 uEye;
uniform float uRough;
out vec4 color;
$LIGHT
void main() {
  vec3 n = normalize(vNormal);
  vec3 v = normalize(uEye - vAt);
  // Some parts are stored with their surface turned inward: the side that is seen is the one that is lit. The triangle
  // says which side that is; the angle of the light would leave a hard edge where a rounded surface turns away.
  if (!gl_FrontFacing) n = -n;
  float nv = max(dot(n, v), 0.02);
  vec3 base = linear(vLook.rgb);
  float a = uRough * uRough;
  float k = (uRough + 1.0) * (uRough + 1.0) / 8.0;
  vec3 sum = base * around(n) * 1.2;
  vec3 r = reflect(-v, n);
  float rim = 0.04 + 0.96 * pow(1.0 - nv, 5.0) * (1.0 - uRough);
  sum += rim * mix(studio(r), around(r), uRough) * 0.3;
  for (int i = 0; i < 5; i++) {
    float nl = dot(n, LAMP[i]);
    if (nl <= 0.0) continue;
    vec3 h = normalize(LAMP[i] + v);
    float nh = max(dot(n, h), 0.0);
    float d = nh * nh * (a * a - 1.0) + 1.0;
    float spread = a * a / (d * d);
    float shade = 1.0 / ((nl * (1.0 - k) + k) * (nv * (1.0 - k) + k));
    float f = 0.04 + 0.96 * pow(1.0 - max(dot(h, v), 0.0), 5.0);
    sum += GLOW[i] * nl * (base + min(spread * shade, 6.0) * f * 0.09);
  }
  color = vec4(shown(sum + base * vLook.a), 1.0);
}
"""

        const val GHOST = """#version 300 es
precision highp float;
in vec3 vAt;
in vec3 vNormal;
flat in vec4 vLook;
uniform vec3 uEye;
out vec4 color;
void main() {
  float facing = abs(dot(normalize(uEye - vAt), normalize(vNormal)));
  float a = 0.012 + 0.15 * pow(1.0 - facing, 2.2);
  color = vec4(vec3(0.561, 0.639, 0.749) * a, a);
}
"""

        const val SKIN = """#version 300 es
precision highp float;
in vec3 vAt;
in vec3 vNormal;
flat in vec4 vLook;
uniform vec3 uEye;
out vec4 color;
$LIGHT
void main() {
  vec3 n = normalize(vNormal);
  float facing = abs(dot(normalize(uEye - vAt), n));
  if (!gl_FrontFacing) n = -n;
  float a = 0.14 + 0.42 * pow(1.0 - facing, 2.2);
  vec3 light = vec3(around(n) * 1.3);
  for (int i = 0; i < 5; i++) light += GLOW[i] * max(dot(n, LAMP[i]), 0.0);
  color = vec4(shown(linear(vLook.rgb) * light) * a, a);
}
"""

        const val DOT_VERTEX = """#version 300 es
precision highp float;
layout(location = 0) in vec2 aCorner;
uniform mat4 uView;
uniform vec3 uAt;
uniform vec3 uRight;
uniform vec3 uUp;
uniform float uSize;
out vec2 vCorner;
void main() {
  vCorner = aCorner;
  gl_Position = uView * vec4(uAt + (uRight * aCorner.x + uUp * aCorner.y) * uSize, 1.0);
}
"""

        /** A dot with a halo: the dot is 1 / 2.3 of the whole. */
        const val DOT = """#version 300 es
precision highp float;
in vec2 vCorner;
uniform vec3 uColor;
out vec4 color;
void main() {
  float d = length(vCorner);
  float w = fwidth(d);
  float a = max(1.0 - smoothstep(0.435 - w, 0.435 + w, d), 0.28 * (1.0 - smoothstep(1.0 - w, 1.0, d)));
  if (a <= 0.0) discard;
  color = vec4(uColor * a, a);
}
"""
    }
}
