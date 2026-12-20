package com.tacticalstrike.game;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.util.Log;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Random;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Tactical Strike renderer.
 * Original Dust2-inspired arena (no Counter-Strike assets), upgraded with:
 * real normals + PBR-ish lighting, tone mapping, sky, planar sun shadows (stencil),
 * dust particles, collision / line-of-sight, articulated animated enemies.
 */
public class GameRenderer implements GLSurfaceView.Renderer {
    // ---------- state read by the HUD ----------
    volatile float moveX, moveY, yaw = 0, pitch = 0;
    volatile boolean firing = false, dead = false, bombPlanted = false, roundWon = false;
    volatile int health = 100, ammo = 30, reserve = 90, kills = 0;
    volatile long bombSeconds = 35;
    volatile float damageFlash = 0f, hitMarker = 0f, reloadLeft = 0f;
    volatile boolean pendingRestart = false;
    volatile boolean defusing = false, bombDefused = false;
    volatile float defuseProgress = 0f;

    // ---------- constants ----------
    private static final float RELOAD_TIME = 1.7f;
    // Scale the whole arena and its collision geometry without changing material/shader quality.
    private static final float WORLD_SCALE = 1.5f;
    private static final float M_SAND = 0f, M_STONE = 1f, M_WOOD = 2f, M_METAL = 3f, M_CLOTH = 4f,
            M_EMIT = 5f, M_SKY = 6f, M_SHADOW = 7f, M_SKIN = 8f;
    private static final int DUST_N = 180;

    private static final float[] WATER = {.035f, .30f, .43f, 1}, WATER_EDGE = {.28f, .38f, .32f, 1};
    private static final float[] SAND = {.66f, .52f, .34f, 1}, SAND_L = {.78f, .65f, .46f, 1},
            SAND_D = {.47f, .36f, .25f, 1}, STONE = {.39f, .39f, .36f, 1},
            METAL = {.16f, .18f, .19f, 1}, WOOD = {.39f, .25f, .13f, 1},
            WOOD_D = {.26f, .16f, .09f, 1}, FLOOR = {.43f, .39f, .31f, 1},
            PLAT = {.53f, .47f, .36f, 1}, DIRT = {.50f, .42f, .30f, 1},
            YELLOW = {.95f, .72f, .08f, 1}, CRATE_B = {.62f, .43f, .23f, 1},
            BARREL = {.22f, .30f, .20f, 1}, SANDBAG = {.58f, .50f, .34f, 1},
            WHITE = {1, 1, 1, 1}, BOMBC = {.10f, .11f, .10f, 1}, RED = {1f, .08f, .04f, 1},
            RED_D = {.25f, .03f, .02f, 1}, GREEN_E = {.1f, .9f, .3f, 1},
            GUN = {.07f, .075f, .08f, 1}, GUN2 = {.12f, .13f, .14f, 1}, FURN = {.27f, .18f, .10f, 1},
            SKINC = {.62f, .45f, .34f, 1}, SLEEVE = {.20f, .24f, .18f, 1},
            FLASHC = {1f, .62f, .2f, 1}, LENS = {.10f, .35f, .55f, 1},
            BELT = {.10f, .09f, .07f, 1}, VESTC = {.11f, .12f, .11f, 1}, VEST2 = {.16f, .15f, .11f, 1},
            MASK = {.07f, .07f, .08f, 1}, HELM = {.16f, .18f, .14f, 1}, GOGGLE = {.05f, .06f, .07f, 1},
            BOOT = {.08f, .07f, .06f, 1};
    private static final float[][] SHIRT = {{.24f, .27f, .20f, 1}, {.31f, .27f, .20f, 1}, {.20f, .22f, .27f, 1}};
    private static final float[][] PANTS = {{.17f, .19f, .15f, 1}, {.22f, .20f, .15f, 1}, {.13f, .14f, .17f, 1}};

    // ---------- shaders ----------
    private static final String V =
            "attribute vec3 aPos;attribute vec3 aNormal;uniform mat4 uMVP;uniform mat4 uModel;uniform vec3 uScale;" +
            "varying vec3 vWorld;varying vec3 vNormal;" +
            "void main(){vec4 w=uModel*vec4(aPos,1.0);vWorld=w.xyz;vec3 n=aNormal/(uScale*uScale);" +
            "vNormal=(uModel*vec4(n,0.0)).xyz;gl_Position=uMVP*vec4(aPos,1.0);}";

    private static final String F =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n" +
            "varying vec3 vWorld;varying vec3 vNormal;uniform vec4 uColor;uniform vec3 uCamera;uniform float uTime;" +
            "uniform float uMaterial;uniform float uFlash;uniform vec3 uFlashPos;" +
            "float h21(vec2 p){p=fract(p*vec2(123.34,456.21));p+=dot(p,p+45.32);return fract(p.x*p.y);}" +
            "float n2(vec2 p){vec2 i=floor(p);vec2 f=fract(p);f=f*f*(3.0-2.0*f);" +
            "return mix(mix(h21(i),h21(i+vec2(1.0,0.0)),f.x),mix(h21(i+vec2(0.0,1.0)),h21(i+vec2(1.0,1.0)),f.x),f.y);}" +
            "float fbm(vec2 p){return n2(p)*.5+n2(p*2.03)*.25+n2(p*4.11)*.125+n2(p*8.3)*.0625;}" +
            "vec3 lin(vec3 c){return pow(c,vec3(2.2));}" +
            "vec3 tone(vec3 c){c=(c*(2.51*c+.03))/(c*(2.43*c+.59)+.14);return pow(clamp(c,0.0,1.0),vec3(0.4545));}" +
            "void main(){" +
            "vec3 L=normalize(vec3(-.45,.82,.34));float m=uMaterial;" +
            "if(m>6.5&&m<7.5){gl_FragColor=vec4(0.0,0.0,0.02,uColor.a);return;}" +
            "if(m>5.5&&m<6.5){vec3 d=normalize(vWorld-uCamera);float h=clamp(d.y,0.0,1.0);" +
            "vec3 sky=mix(vec3(.62,.64,.58),vec3(.10,.28,.62),pow(h,.5));" +
            "float s=max(dot(d,L),0.0);sky+=vec3(1.0,.8,.5)*(pow(s,300.0)*3.0+pow(s,10.0)*.35);" +
            "vec2 cuv=d.xz/(abs(d.y)+.3)*1.4+uTime*.012;sky=mix(sky,vec3(.95),smoothstep(.55,.92,fbm(cuv*2.0))*.4*step(0.0,d.y));" +
            "sky=mix(sky,vec3(.30,.24,.16),smoothstep(0.0,-.25,d.y));" +
            "gl_FragColor=vec4(tone(sky),1.0);return;}" +
            "if(m>4.5&&m<5.5){gl_FragColor=vec4(tone(lin(uColor.rgb)*2.5),1.0);return;}" +
            "vec3 N=normalize(vNormal);vec3 toCam=uCamera-vWorld;float dist=length(toCam);vec3 V=toCam/dist;" +
            "vec3 an=abs(N);vec2 uv;if(an.y>an.x&&an.y>an.z)uv=vWorld.xz;else if(an.x>an.z)uv=vWorld.zy;else uv=vWorld.xy;" +
            "vec3 alb=lin(uColor.rgb);float spec=.04;float shin=16.0;float n=fbm(uv*1.7);float fine=n2(uv*23.0);" +
            "if(m<.5){float blk=1.0;if(an.y<.5){vec2 b=uv*vec2(.8,1.5);b.x+=floor(b.y)*.5;vec2 f=fract(b);" +
            "blk=mix(.7,1.0,min(smoothstep(0.0,.06,f.x),smoothstep(0.0,.08,f.y)));}" +
            "alb*=(.75+n*.6)*(.93+fine*.14)*blk;spec=.05;}" +
            "else if(m<1.5){alb*=(.7+n*.65)*(.92+fine*.16);spec=.08;shin=24.0;}" +
            "else if(m<2.5){float g=sin((uv.x+uv.y)*38.0+n*7.0)*.5+.5;alb*=.72+g*.32+fine*.08;spec=.08;shin=20.0;}" +
            "else if(m<3.5){alb*=.75+fine*.3+n*.2;spec=.9;shin=64.0;}" +
            "else if(m<4.5){alb*=.85+fine*.22+sin(uv.x*90.0)*sin(uv.y*90.0)*.03;spec=.02;}" +
            "else{alb*=.95+n*.1;spec=.15;shin=24.0;}" +
            "float ndl=dot(N,L);" +
            "float tun=step(15.5,vWorld.x)*step(vWorld.x,22.0)*step(vWorld.z,-11.3)*step(-42.7,vWorld.z)*step(vWorld.y,4.2);" +
            "float sunVis=mix(1.0,.12,tun);float diff=max(ndl,0.0)*sunVis;" +
            "vec3 sunCol=vec3(1.0,.9,.72)*2.6;" +
            "vec3 amb=mix(vec3(.30,.24,.17),vec3(.34,.46,.70),N.y*.5+.5)*mix(1.0,.5,tun);" +
            "float ao=mix(.5,1.0,smoothstep(0.0,1.6,vWorld.y));" +
            "vec3 H=normalize(L+V);float sp=pow(max(dot(N,H),0.0),shin)*spec*step(0.0,ndl)*sunVis;" +
            "vec3 col=alb*(amb*ao+sunCol*diff*.9)+sunCol*sp*.35;" +
            "float fres=pow(1.0-max(dot(N,V),0.0),4.0);col+=vec3(.45,.5,.55)*fres*spec*.5;" +
            "if(uFlash>.01){vec3 tl=uFlashPos-vWorld;float dl=length(tl);float att=uFlash*5.0/(1.0+dl*dl*.5);" +
            "col+=vec3(1.0,.62,.28)*max(dot(N,tl/dl),0.0)*att*alb;}" +
            "float fogAmt=1.0-exp(-dist*.018);" +
            "vec3 fogCol=mix(vec3(.45,.50,.50),vec3(1.0,.74,.45),pow(max(dot(-V,L),0.0),5.0)*.6);" +
            "col=mix(col,fogCol,clamp(fogAmt,0.0,.85));" +
            "gl_FragColor=vec4(tone(col),1.0);}";

    private static final String PV =
            "attribute vec3 aPos;uniform mat4 uVP;uniform float uTime;uniform float uPS;varying float vA;" +
            "void main(){vec3 p=aPos;p.x+=sin(uTime*.35+aPos.z*1.7)*1.3;p.z+=cos(uTime*.3+aPos.x*1.3)*1.3;" +
            "p.y=mod(aPos.y+uTime*.12+sin(uTime*.5+aPos.x)*.3,7.0);" +
            "vec4 c=uVP*vec4(p,1.0);gl_Position=c;float d=max(c.w,.5);gl_PointSize=clamp(uPS/d,1.5,10.0);" +
            "vA=clamp(1.0-c.w/50.0,0.0,1.0);}";
    private static final String PF =
            "precision mediump float;varying float vA;" +
            "void main(){float d=length(gl_PointCoord-vec2(.5));float a=(1.0-smoothstep(0.0,.5,d))*vA*.35;" +
            "gl_FragColor=vec4(1.0,.93,.78,a);}";

    // ---------- GL handles ----------
    private int program, dustProg;
    private int posH, nrmH, mvpH, modelH, scaleH, colorH, camH, timeH, matH, flashH, flashPosH;
    private int dPos, dVP, dTime, dPS;
    private FloatBuffer cube, dust;
    private int surfH = 720;
    private boolean levelBuilt = false;

    // ---------- matrices ----------
    private final float[] proj = new float[16], wproj = new float[16], view = new float[16], vp = new float[16];
    private final float[] model = new float[16], mvp = new float[16], tmp = new float[16];
    private final float[] ebase = new float[16], gbase = new float[16], wbase = new float[16],
            tbase = new float[16], limbM = new float[16];
    private final float[] shadowM = new float[16];
    private boolean shadowPass = false;

    // ---------- game state ----------
    private long last = System.nanoTime(), lastShot = 0, bombStart = 0;
    private float gameTime = 0f, recoil = 0f, walkPhase = 0f, muzzleT = 0f, kick = 0f, kickYaw = 0f, camY = 1.68f;
    private float flashRot = 0f;
    private float jumpHeight = 0f, jumpVelocity = 0f;
    private float px = 0, pz = 6.75f, bombX = -16.2f, bombZ = -37.8f;
    private final GameAudio audio;

    public GameRenderer(GameAudio audio) { this.audio = audio; }
    private final ArrayList<Enemy> enemies = new ArrayList<>();
    private final ArrayList<Solid> solids = new ArrayList<>();
    private final ArrayList<float[]> colliders = new ArrayList<>();
    private final ArrayList<float[]> sparks = new ArrayList<>();
    private final Random random = new Random(7);
    private final float[] ro = new float[3], rd = new float[3];

    private static final class Solid {
        float x, y, z, sx, sy, sz, yaw, m;
        float[] c;
        boolean cast;
        Solid(float x, float y, float z, float sx, float sy, float sz, float yaw, float[] c, float m, boolean cast) {
            this.x = x; this.y = y; this.z = z; this.sx = sx; this.sy = sy; this.sz = sz;
            this.yaw = yaw; this.c = c; this.m = m; this.cast = cast;
        }
    }

    private static final class Enemy {
        float x, z, hp = 100, yaw, phase, moving, hitT, deadT, flashT, side = 1f, stuck;
        int variant;
        long attack;
        Enemy(float a, float b, int v) { x = a; z = b; variant = v; side = (v % 2 == 0) ? 1f : -1f; }
    }

    // ===================================================================
    //  GL setup
    // ===================================================================
    @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(.5f, .6f, .7f, 1);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthFunc(GLES20.GL_LEQUAL);
        GLES20.glEnable(GLES20.GL_CULL_FACE);
        GLES20.glCullFace(GLES20.GL_BACK);
        program = link(V, F);
        posH = GLES20.glGetAttribLocation(program, "aPos");
        nrmH = GLES20.glGetAttribLocation(program, "aNormal");
        mvpH = GLES20.glGetUniformLocation(program, "uMVP");
        modelH = GLES20.glGetUniformLocation(program, "uModel");
        scaleH = GLES20.glGetUniformLocation(program, "uScale");
        colorH = GLES20.glGetUniformLocation(program, "uColor");
        camH = GLES20.glGetUniformLocation(program, "uCamera");
        timeH = GLES20.glGetUniformLocation(program, "uTime");
        matH = GLES20.glGetUniformLocation(program, "uMaterial");
        flashH = GLES20.glGetUniformLocation(program, "uFlash");
        flashPosH = GLES20.glGetUniformLocation(program, "uFlashPos");
        dustProg = link(PV, PF);
        dPos = GLES20.glGetAttribLocation(dustProg, "aPos");
        dVP = GLES20.glGetUniformLocation(dustProg, "uVP");
        dTime = GLES20.glGetUniformLocation(dustProg, "uTime");
        dPS = GLES20.glGetUniformLocation(dustProg, "uPS");
        buildCube();
        buildDust();
        float lx = -.45f, ly = .82f, lz = .34f, h = .02f;
        float[] s = {1, 0, 0, 0, -lx / ly, 0, -lz / ly, 0, 0, 0, 1, 0, lx / ly * h, h, lz / ly * h, 1};
        System.arraycopy(s, 0, shadowM, 0, 16);
        if (!levelBuilt) {
            buildLevel();
            levelBuilt = true;
            spawn();
        }
    }

    @Override public void onSurfaceChanged(GL10 gl, int w, int h) {
        surfH = h;
        GLES20.glViewport(0, 0, w, h);
        float asp = (float) w / h;
        Matrix.perspectiveM(proj, 0, 70, asp, .15f, 180f);
        Matrix.perspectiveM(wproj, 0, 55, asp, .03f, 10f);
    }

    private int shader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) Log.e("TacticalStrike", "Shader error: " + GLES20.glGetShaderInfoLog(s));
        return s;
    }

    private int link(String vs, String fs) {
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vs));
        GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fs));
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) Log.e("TacticalStrike", "Link error: " + GLES20.glGetProgramInfoLog(p));
        return p;
    }

    private void buildCube() {
        float[][] faces = {
                {1, 0, 0, 0, 1, 0, 0, 0, 1}, {-1, 0, 0, 0, 0, 1, 0, 1, 0},
                {0, 1, 0, 0, 0, 1, 1, 0, 0}, {0, -1, 0, 1, 0, 0, 0, 0, 1},
                {0, 0, 1, 1, 0, 0, 0, 1, 0}, {0, 0, -1, 0, 1, 0, 1, 0, 0}};
        int[][] q = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
        int[] tri = {0, 1, 2, 0, 2, 3};
        float[] v = new float[6 * 6 * 6];
        int i = 0;
        for (float[] f : faces) {
            for (int k : tri) {
                float a = q[k][0] * .5f, b = q[k][1] * .5f;
                v[i++] = f[0] * .5f + f[3] * a + f[6] * b;
                v[i++] = f[1] * .5f + f[4] * a + f[7] * b;
                v[i++] = f[2] * .5f + f[5] * a + f[8] * b;
                v[i++] = f[0]; v[i++] = f[1]; v[i++] = f[2];
            }
        }
        cube = ByteBuffer.allocateDirect(v.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        cube.put(v).position(0);
    }

    private void buildDust() {
        Random r = new Random(3);
        float[] d = new float[DUST_N * 3];
        for (int i = 0; i < DUST_N; i++) {
            d[i * 3] = (r.nextFloat() - .5f) * 48.6f;
            d[i * 3 + 1] = r.nextFloat() * 7f;
            d[i * 3 + 2] = -51.3f + r.nextFloat() * 75.6f;
        }
        dust = ByteBuffer.allocateDirect(d.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        dust.put(d).position(0);
    }

    private void bindCube() {
        cube.position(0);
        GLES20.glEnableVertexAttribArray(posH);
        GLES20.glVertexAttribPointer(posH, 3, GLES20.GL_FLOAT, false, 24, cube);
        cube.position(3);
        GLES20.glEnableVertexAttribArray(nrmH);
        GLES20.glVertexAttribPointer(nrmH, 3, GLES20.GL_FLOAT, false, 24, cube);
    }

    // ===================================================================
    //  Level definition (also used for collision / line of sight)
    // ===================================================================
    private void box(float x, float y, float z, float sx, float sy, float sz, float yawDeg,
                     float[] c, float m, boolean collide, boolean cast) {
        solids.add(new Solid(x * WORLD_SCALE, y * WORLD_SCALE, z * WORLD_SCALE,
                sx * WORLD_SCALE, sy * WORLD_SCALE, sz * WORLD_SCALE, yawDeg, c, m, cast));
        if (collide) addCollider(x, y, z, sx, sy, sz);
    }
    private void addCollider(float x, float y, float z, float sx, float sy, float sz) {
        x *= WORLD_SCALE; y *= WORLD_SCALE; z *= WORLD_SCALE;
        sx *= WORLD_SCALE; sy *= WORLD_SCALE; sz *= WORLD_SCALE;
        colliders.add(new float[]{x - sx / 2, y - sy / 2, z - sz / 2, x + sx / 2, y + sy / 2, z + sz / 2});
    }
    private void wall(float x, float y, float z, float sx, float sy, float sz, float[] c, float m) {
        box(x, y, z, sx, sy, sz, 0f, c, m, true, true);
    }
    private void decor(float x, float y, float z, float sx, float sy, float sz, float[] c, float m) {
        box(x, y, z, sx, sy, sz, 0f, c, m, false, true);
    }
    private void flat(float x, float y, float z, float sx, float sy, float sz, float[] c, float m) {
        box(x, y, z, sx, sy, sz, 0f, c, m, false, false);
    }
    private void crate(float x, float y, float z, float sx, float sy, float sz) {
        wall(x, y, z, sx, sy, sz, WOOD, M_WOOD);
        decor(x, y + sy * .28f, z - sz * .505f, sx * .88f, .09f, .035f, CRATE_B, M_WOOD);
        decor(x - sx * .28f, y, z - sz * .51f, .09f, sy * .85f, .035f, CRATE_B, M_WOOD);
        decor(x, y, z + sz * .505f, sx * .9f, .09f, .035f, CRATE_B, M_WOOD);
    }
    private void barrel(float x, float z) {
        box(x, .5f, z, .62f, 1f, .62f, 0f, BARREL, M_METAL, false, true);
        box(x, .5f, z, .62f, 1f, .62f, 45f, BARREL, M_METAL, false, true);
        decor(x, .98f, z, .66f, .05f, .66f, METAL, M_METAL);
        addCollider(x, .5f, z, .72f, 1f, .72f);
    }
    private void siteMark(float x, float z) {
        flat(x, .025f, z - 3.1f, 4.2f, .035f, .09f, YELLOW, M_SAND);
        flat(x, .025f, z + 3.1f, 4.2f, .035f, .09f, YELLOW, M_SAND);
        flat(x - 2.05f, .025f, z, .09f, .035f, 6.2f, YELLOW, M_SAND);
        flat(x + 2.05f, .025f, z, .09f, .035f, 6.2f, YELLOW, M_SAND);
    }

    private void buildLevel() {
        solids.clear();
        colliders.clear();
        flat(0, -.22f, -10, 38, .42f, 58, FLOOR, M_SAND);
        // dirt paths worn into the lanes
        flat(-9.6f, -.004f, -15, 3.6f, .02f, 26, DIRT, M_SAND);
        flat(2.9f, -.004f, -14, 3.8f, .02f, 24, DIRT, M_SAND);
        flat(13.85f, -.004f, -20, 3.8f, .02f, 22, DIRT, M_SAND);
        flat(0, -.004f, 5, 20, .02f, 8, DIRT, M_SAND);
        // perimeter
        wall(-18, 2, -10, 1.1f, 4.2f, 58, SAND_D, M_SAND);
        wall(18, 2, -10, 1.1f, 4.2f, 58, SAND_D, M_SAND);
        wall(0, 2, -39, 38, 4.2f, 1.1f, SAND_D, M_SAND);
        wall(0, 2, 19, 38, 4.2f, 1.1f, SAND_D, M_SAND);
        // Long A
        wall(-12, 1.5f, -15, 1.0f, 3, 28, SAND, M_SAND);
        wall(-7.3f, 1.5f, -15, 1.0f, 3, 28, SAND_L, M_SAND);
        decor(-12, 3.2f, -15, 1.35f, .35f, 28, SAND_D, M_STONE);
        decor(-7.3f, 3.2f, -15, 1.35f, .35f, 28, SAND_D, M_STONE);
        for (int i = 0; i < 7; i++) {
            decor(-12, 4.0f, -27 + i * 3.8f, 1.35f, .5f, 1.1f, SAND_L, M_SAND);
            decor(-7.3f, 4.0f, -27 + i * 3.8f, 1.35f, .5f, 1.1f, SAND_L, M_SAND);
        }
        // Mid
        wall(0, 1.6f, -15, 1.0f, 3.2f, 25, SAND_D, M_SAND);
        wall(5.8f, 1.6f, -15, 1.0f, 3.2f, 25, SAND, M_SAND);
        wall(2.9f, 2.9f, -26, 7.8f, .55f, 1.0f, SAND_L, M_STONE);
        wall(2.9f, 2.9f, -5, 7.8f, .55f, 1.0f, SAND_L, M_STONE);
        // B tunnels
        wall(11.5f, 1.5f, -20, 1.0f, 3, 23, SAND_D, M_SAND);
        wall(16.2f, 1.5f, -20, 1.0f, 3, 23, SAND, M_SAND);
        wall(13.85f, 3.15f, -20, 5.7f, .55f, 23, SAND_D, M_STONE);
        for (int i = 0; i < 5; i++) {
            float z = -29 + i * 4.4f;
            wall(11.9f, 1.5f, z, .45f, 3.1f, .65f, SAND_L, M_STONE);
            wall(15.8f, 1.5f, z, .45f, 3.1f, .65f, SAND_L, M_STONE);
            decor(13.85f, 3.55f, z + 2.2f, 5.7f, .18f, .22f, WOOD_D, M_WOOD);
        }
        wall(13.9f, 3.4f, -8, 5.6f, .7f, .8f, SAND_L, M_STONE);
        wall(11.4f, 1.7f, -8, .55f, 3.4f, .8f, SAND_L, M_STONE);
        wall(16.4f, 1.7f, -8, .55f, 3.4f, .8f, SAND_L, M_STONE);
        // A site
        flat(-12, .08f, -28, 8, .16f, 8, PLAT, M_STONE);
        crate(-14, .85f, -27, 1.8f, 1.7f, 1.8f);
        crate(-9.8f, .65f, -30, 1.4f, 1.3f, 1.4f);
        barrel(-15.6f, -31f);
        barrel(-14.8f, -31.4f);
        wall(-10.5f, .25f, -24.2f, 2.4f, .5f, .6f, SANDBAG, M_CLOTH);
        wall(-9.8f, .70f, -24.2f, 1.6f, .4f, .6f, SANDBAG, M_CLOTH);
        // B site
        flat(14, .08f, -32, 8, .16f, 8, PLAT, M_STONE);
        wall(10.5f, 2.0f, -34, .7f, 4, .7f, SAND_L, M_STONE);
        wall(17.5f, 2.0f, -34, .7f, 4, .7f, SAND_L, M_STONE);
        crate(13, .8f, -29, 1.8f, 1.6f, 1.8f);
        crate(16, .65f, -36, 1.5f, 1.3f, 1.5f);
        barrel(11.2f, -37f);
        wall(15.8f, .25f, -30.5f, 2.4f, .5f, .6f, SANDBAG, M_CLOTH);
        // Mid cover
        crate(2, .65f, -12, 2.4f, 1.3f, 1.5f);
        crate(7, .55f, -18, 2, 1.1f, 1.4f);
        // Wall trim and rubble
        for (int i = 0; i < 9; i++) {
            float z = -34 + i * 5.2f;
            decor(-17.35f, 1.0f, z, .12f, .18f, 2.2f, SAND_L, M_STONE);
            decor(17.35f, 1.0f, z, .12f, .18f, 2.2f, SAND_L, M_STONE);
        }
        Random r = new Random(11);
        for (int i = 0; i < 22; i++) {
            float rx = (r.nextFloat() - .5f) * 32f, rz = -36f + r.nextFloat() * 52f;
            float s = .12f + r.nextFloat() * .22f;
            box(rx, s * .4f, rz, s * 1.4f, s * .8f, s, r.nextFloat() * 90f, SAND_D, M_STONE, false, false);
        }
        // Expanded oasis lake: layered shore, reflective blue water and rocky banks.
        flat(-13f, .015f, 8.5f, 12.8f, .10f, 10.2f, WATER_EDGE, M_STONE);
        flat(-13f, .085f, 8.5f, 10.8f, .035f, 8.2f, WATER, M_METAL);
        // Irregular shoreline rocks and reeds frame the lake without blocking the combat lanes.
        for (int i = 0; i < 12; i++) {
            float a = (float) (i * Math.PI * 2.0 / 12.0);
            float rx = -13f + (float) Math.cos(a) * 5.8f;
            float rz = 8.5f + (float) Math.sin(a) * 4.5f;
            decor(rx, .22f, rz, .55f + (i % 3) * .16f, .35f + (i % 2) * .12f,
                    .48f, i % 2 == 0 ? SAND_D : STONE, M_STONE);
            if (i % 3 == 0) {
                decor(rx + .35f, .55f, rz - .25f, .07f, .75f, .07f, GREEN_E, M_CLOTH);
                decor(rx + .48f, .48f, rz - .10f, .06f, .60f, .06f, GREEN_E, M_CLOTH);
            }
        }
        siteMark(-12, -28);
        siteMark(14, -32);
    }

    // ===================================================================
    //  Collision helpers
    // ===================================================================
    private boolean blockedAt(float x, float z, float r) {
        for (int i = 0; i < colliders.size(); i++) {
            float[] b = colliders.get(i);
            if (b[1] > 1.8f || b[4] < .45f) continue;
            if (x > b[0] - r && x < b[3] + r && z > b[2] - r && z < b[5] + r) return true;
        }
        return false;
    }

    private float rayBox(float[] b) {
        float tmin = 0f, tmax = 1e9f;
        for (int i = 0; i < 3; i++) {
            if (Math.abs(rd[i]) < 1e-6f) {
                if (ro[i] < b[i] || ro[i] > b[i + 3]) return -1f;
            } else {
                float inv = 1f / rd[i];
                float t1 = (b[i] - ro[i]) * inv, t2 = (b[i + 3] - ro[i]) * inv;
                if (t1 > t2) { float t = t1; t1 = t2; t2 = t; }
                if (t1 > tmin) tmin = t1;
                if (t2 < tmax) tmax = t2;
                if (tmin > tmax) return -1f;
            }
        }
        return tmin;
    }

    private float wallDist(float ox, float oy, float oz, float dx, float dy, float dz, float maxT) {
        ro[0] = ox; ro[1] = oy; ro[2] = oz;
        rd[0] = dx; rd[1] = dy; rd[2] = dz;
        float best = maxT;
        for (int i = 0; i < colliders.size(); i++) {
            float t = rayBox(colliders.get(i));
            if (t >= 0f && t < best) best = t;
        }
        return best;
    }

    private boolean hasLOS(Enemy e) {
        float dx = px - e.x, dy = camY - 1.55f, dz = pz - e.z;
        float d3 = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d3 < .01f) return true;
        float t = wallDist(e.x, 1.55f, e.z, dx / d3, dy / d3, dz / d3, d3);
        return t >= d3 - .2f;
    }

    // ===================================================================
    //  Public controls (called from UI thread)
    // ===================================================================
    public void setMove(float x, float y) { moveX = x; moveY = y; }
    public void look(float x, float y) { yaw -= x; pitch = Math.max(-1.05f, Math.min(1.05f, pitch + y)); }
    public void setFire(boolean f) { firing = f; }
    public void jump() { if (jumpHeight <= 0.001f && !dead && !roundWon) jumpVelocity = 5.4f; }
    public void reload() { if (ammo < 30 && reserve > 0 && reloadLeft <= 0f && !dead) { reloadLeft = RELOAD_TIME; audio.playReload(); } }
    public boolean canDefuse() {
        if (!bombPlanted || roundWon || dead) return false;
        float dx = px - bombX, dz = pz - bombZ;
        return dx * dx + dz * dz <= 16f;
    }
    public void setDefusing(boolean active) { defusing = active && canDefuse(); }
    public boolean canPlant() {
        float ax = px + 16.2f, az = pz + 37.8f, bx = px - 18.9f, bz = pz + 43.2f;
        return !bombPlanted && !roundWon && (ax * ax + az * az < 22.315f || bx * bx + bz * bz < 22.315f);
    }
    public void plantBomb() {
        if (canPlant()) {
            float ax = px + 16.2f, az = pz + 37.8f, bx = px - 18.9f, bz = pz + 43.2f;
            if (ax * ax + az * az < bx * bx + bz * bz) { bombX = -16.2f; bombZ = -37.8f; } else { bombX = 18.9f; bombZ = -43.2f; }
            bombPlanted = true; bombStart = System.nanoTime(); bombSeconds = 35;
            audio.playPlant();
        }
    }
    public void restart() { pendingRestart = true; }

    private void doRestart() {
        health = 100; ammo = 30; reserve = 90; kills = 0; px = 0; pz = 6.75f; yaw = 0; pitch = 0;
        dead = false; bombPlanted = false; roundWon = false; bombSeconds = 35; reloadLeft = 0f;
        defusing = false; bombDefused = false; defuseProgress = 0f;
        damageFlash = 0f; kick = 0f; kickYaw = 0f;
        enemies.clear(); sparks.clear(); spawn();
    }

    private void spawn() {
        for (int i = 0; i < 15; i++) {
            for (int tries = 0; tries < 120; tries++) {
                float x = (random.nextFloat() - .5f) * 45f, z = -12f - random.nextFloat() * 43f;
                if (!blockedAt(x, z, .8f)) { enemies.add(new Enemy(x, z, i % 3)); break; }
            }
        }
    }

    // ===================================================================
    //  Frame
    // ===================================================================
    @Override public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        float dt = Math.min(.05f, (now - last) / 1e9f);
        last = now;
        gameTime += dt;
        if (pendingRestart) { pendingRestart = false; doRestart(); }
        recoil = Math.max(0f, recoil - dt * 9f);
        muzzleT = Math.max(0f, muzzleT - dt);
        kick = Math.max(0f, kick - dt * .35f);
        kickYaw *= Math.max(0f, 1f - dt * 3f);
        damageFlash = Math.max(0f, damageFlash - dt * 1.8f);
        hitMarker = Math.max(0f, hitMarker - dt);
        for (int i = sparks.size() - 1; i >= 0; i--) {
            float[] s = sparks.get(i);
            s[3] += dt;
            if (s[3] > .35f) sparks.remove(i);
        }
        if (!dead && !roundWon) update(dt, now);
        else for (Enemy e : enemies) if (e.hp <= 0) e.deadT += dt;

        float moveAmt = Math.min(1f, Math.abs(moveX) + Math.abs(moveY));
        camY = 1.68f + jumpHeight + (float) Math.sin(walkPhase * 2f) * .025f * moveAmt;
        float aimYaw = yaw + kickYaw, aimPitch = pitch + kick;
        float cp = (float) Math.cos(aimPitch), sp = (float) Math.sin(aimPitch);
        float cy = (float) Math.cos(aimYaw), sy = (float) Math.sin(aimYaw);
        float fx = -sy * cp, fy = sp, fz = -cy * cp;
        Matrix.setLookAtM(view, 0, px, camY, pz, px + fx, camY + fy, pz + fz, 0, 1, 0);
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT | GLES20.GL_STENCIL_BUFFER_BIT);
        GLES20.glUseProgram(program);
        GLES20.glUniform3f(camH, px, camY, pz);
        GLES20.glUniform1f(timeH, gameTime);
        GLES20.glUniform1f(flashH, muzzleT / .07f);
        GLES20.glUniform3f(flashPosH, px + fx * 1.1f, camY - .1f + fy * 1.1f, pz + fz * 1.1f);
        bindCube();
        shadowPass = false;

        // sky
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_CULL_FACE);
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, px, camY, pz);
        drawCube(120, 120, 120, WHITE, M_SKY);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glEnable(GLES20.GL_CULL_FACE);

        // world
        drawSolids();
        for (Enemy e : enemies) drawEnemy(e);
        drawSparks();

        // planar sun shadows (stencil keeps overlaps from double-darkening)
        shadowPass = true;
        GLES20.glEnable(GLES20.GL_STENCIL_TEST);
        GLES20.glStencilFunc(GLES20.GL_EQUAL, 0, 0xFF);
        GLES20.glStencilOp(GLES20.GL_KEEP, GLES20.GL_KEEP, GLES20.GL_INCR);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        GLES20.glDisable(GLES20.GL_CULL_FACE);
        GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL);
        GLES20.glPolygonOffset(-1f, -1f);
        GLES20.glUniform4f(colorH, 0f, 0f, 0f, .42f);
        GLES20.glUniform1f(matH, M_SHADOW);
        drawSolids();
        for (Enemy e : enemies) drawEnemy(e);
        GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL);
        GLES20.glDisable(GLES20.GL_STENCIL_TEST);
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glDepthMask(true);
        GLES20.glEnable(GLES20.GL_CULL_FACE);
        shadowPass = false;

        drawDust();
        drawWeapon(aimYaw, aimPitch);
    }

    // ===================================================================
    //  Drawing primitives
    // ===================================================================
    private void drawCube(float sx, float sy, float sz, float[] c, float m) {
        if (shadowPass && (m == M_EMIT || m == M_SKY)) return;
        Matrix.scaleM(model, 0, sx, sy, sz);
        if (shadowPass) {
            Matrix.multiplyMM(tmp, 0, shadowM, 0, model, 0);
            Matrix.multiplyMM(mvp, 0, vp, 0, tmp, 0);
        } else {
            Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
            GLES20.glUniform4f(colorH, c[0], c[1], c[2], c[3]);
            GLES20.glUniform1f(matH, m);
        }
        GLES20.glUniformMatrix4fv(mvpH, 1, false, mvp, 0);
        GLES20.glUniformMatrix4fv(modelH, 1, false, model, 0);
        GLES20.glUniform3f(scaleH, sx, sy, sz);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36);
    }

    private void part(float[] base, float lx, float ly, float lz, float rx, float ry, float rz,
                      float sx, float sy, float sz, float[] c, float m) {
        System.arraycopy(base, 0, model, 0, 16);
        Matrix.translateM(model, 0, lx, ly, lz);
        if (rz != 0f) Matrix.rotateM(model, 0, rz, 0, 0, 1);
        if (ry != 0f) Matrix.rotateM(model, 0, ry, 0, 1, 0);
        if (rx != 0f) Matrix.rotateM(model, 0, rx, 1, 0, 0);
        drawCube(sx, sy, sz, c, m);
    }

    /** Limb hanging from a pivot, swinging about X (and Y), with an end block (boot / hand). */
    private void limb(float[] base, float hx, float hy, float hz, float angX, float angY,
                      float len, float w, float d, float[] c, float m,
                      float[] ec, float esx, float esy, float esz, float em) {
        System.arraycopy(base, 0, limbM, 0, 16);
        Matrix.translateM(limbM, 0, hx, hy, hz);
        if (angY != 0f) Matrix.rotateM(limbM, 0, angY, 0, 1, 0);
        if (angX != 0f) Matrix.rotateM(limbM, 0, angX, 1, 0, 0);
        System.arraycopy(limbM, 0, model, 0, 16);
        Matrix.translateM(model, 0, 0, -len * .5f, 0);
        drawCube(w, len, d, c, m);
        System.arraycopy(limbM, 0, model, 0, 16);
        Matrix.translateM(model, 0, 0, -len + esy * .2f, -esz * .1f);
        drawCube(esx, esy, esz, ec, em);
    }

    private void drawSolids() {
        for (int i = 0; i < solids.size(); i++) {
            Solid s = solids.get(i);
            if (shadowPass && !s.cast) continue;
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, s.x, s.y, s.z);
            if (s.yaw != 0f) Matrix.rotateM(model, 0, s.yaw, 0, 1, 0);
            drawCube(s.sx, s.sy, s.sz, s.c, s.m);
        }
        if (bombPlanted) drawBomb();
    }

    private void drawBomb() {
        Matrix.setIdentityM(tbase, 0);
        Matrix.translateM(tbase, 0, bombX, 0, bombZ);
        boolean on = ((int) (gameTime * 2.5f)) % 2 == 0;
        part(tbase, 0, .14f, 0, 0, 0, 0, .50f, .28f, .36f, BOMBC, M_METAL);
        part(tbase, .12f, .30f, -.10f, 0, 0, 0, .09f, .04f, .09f, on ? RED : RED_D, on ? M_EMIT : M_METAL);
        part(tbase, -.10f, .29f, 0, 0, 0, 0, .18f, .025f, .10f, GREEN_E, M_EMIT);
        part(tbase, 0, .30f, .12f, 0, 0, 0, .40f, .02f, .02f, METAL, M_METAL);
    }

    private void drawSparks() {
        Matrix.setIdentityM(tbase, 0);
        for (int i = 0; i < sparks.size(); i++) {
            float[] s = sparks.get(i);
            float k = 1f - s[3] / .35f;
            float sz = .05f + (1f - k) * .12f;
            float[] col = {s[4] * k + .1f, s[5] * k, s[6] * k, 1};
            part(tbase, s[0], s[1] + s[3] * .5f, s[2], s[3] * 300f, s[3] * 200f, 0, sz, sz, sz, col, M_EMIT);
        }
    }

    private void drawDust() {
        GLES20.glUseProgram(dustProg);
        GLES20.glUniformMatrix4fv(dVP, 1, false, vp, 0);
        GLES20.glUniform1f(dTime, gameTime);
        GLES20.glUniform1f(dPS, surfH * .02f);
        GLES20.glDepthMask(false);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
        dust.position(0);
        GLES20.glEnableVertexAttribArray(dPos);
        GLES20.glVertexAttribPointer(dPos, 3, GLES20.GL_FLOAT, false, 0, dust);
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, DUST_N);
        GLES20.glDisableVertexAttribArray(dPos);
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glDepthMask(true);
        GLES20.glUseProgram(program);
        bindCube();
    }

    // ===================================================================
    //  Enemy
    // ===================================================================
    private void drawEnemy(Enemy e) {
        boolean alive = e.hp > 0;
        if (!alive && e.deadT > 6f && !shadowPass) { /* keep drawing; bodies are cleared on respawn */ }
        float[] shirt = SHIRT[e.variant], pants = PANTS[e.variant];
        float k = alive ? 0f : Math.min(1f, e.deadT * 2.6f);
        Matrix.setIdentityM(ebase, 0);
        Matrix.translateM(ebase, 0, e.x, k * .27f, e.z);
        Matrix.rotateM(ebase, 0, -(float) Math.toDegrees(e.yaw), 0, 1, 0);
        Matrix.rotateM(ebase, 0, k * 88f + (alive ? e.hitT * 9f : 0f), 1, 0, 0);
        float mv = alive ? e.moving : 0f;
        float swing = (float) Math.sin(e.phase) * 34f * mv;
        float ty = Math.abs((float) Math.sin(e.phase)) * .035f * mv + (float) Math.sin(gameTime * 2f + e.x) * .008f;

        // legs + boots
        limb(ebase, -.12f, .92f, 0, swing, 0, .90f, .19f, .22f, pants, M_CLOTH, BOOT, .22f, .12f, .34f, M_CLOTH);
        limb(ebase, .12f, .92f, 0, -swing, 0, .90f, .19f, .22f, pants, M_CLOTH, BOOT, .22f, .12f, .34f, M_CLOTH);
        // torso, vest, belt
        part(ebase, 0, .96f + ty * .5f, 0, 0, 0, 0, .42f, .16f, .26f, BELT, M_CLOTH);
        part(ebase, 0, 1.26f + ty, 0, 0, 0, 0, .44f, .56f, .25f, shirt, M_CLOTH);
        part(ebase, 0, 1.28f + ty, -.03f, 0, 0, 0, .48f, .44f, .27f, VESTC, M_CLOTH);
        part(ebase, 0, 1.12f + ty, -.17f, 0, 0, 0, .30f, .14f, .07f, VEST2, M_CLOTH);
        // head, mask, helmet, goggles
        part(ebase, 0, 1.70f + ty, 0, 0, 0, 0, .21f, .23f, .22f, SKINC, M_SKIN);
        part(ebase, 0, 1.66f + ty, -.012f, 0, 0, 0, .225f, .12f, .225f, MASK, M_CLOTH);
        part(ebase, 0, 1.82f + ty, 0, 0, 0, 0, .26f, .10f, .27f, HELM, M_CLOTH);
        part(ebase, 0, 1.74f + ty, -.115f, 0, 0, 0, .20f, .05f, .02f, GOGGLE, M_METAL);
        // arms holding the rifle
        limb(ebase, .28f, 1.46f + ty, 0, 72f, 8f, .52f, .11f, .12f, shirt, M_CLOTH, SKINC, .09f, .09f, .10f, M_SKIN);
        limb(ebase, -.28f, 1.46f + ty, 0, 80f, -14f, .52f, .11f, .12f, shirt, M_CLOTH, SKINC, .09f, .09f, .10f, M_SKIN);
        // rifle
        System.arraycopy(ebase, 0, gbase, 0, 16);
        Matrix.translateM(gbase, 0, .15f, 1.30f + ty, -.42f + (e.flashT > 0f ? .05f : 0f));
        part(gbase, 0, 0, 0, 0, 0, 0, .065f, .09f, .46f, GUN, M_METAL);
        part(gbase, 0, -.005f, -.30f, 0, 0, 0, .07f, .075f, .24f, FURN, M_WOOD);
        part(gbase, 0, .01f, -.50f, 0, 0, 0, .025f, .025f, .26f, METAL, M_METAL);
        part(gbase, 0, -.01f, .32f, 0, 0, 0, .055f, .11f, .22f, FURN, M_WOOD);
        part(gbase, 0, -.13f, -.03f, 0, 0, 0, .045f, .18f, .08f, GUN, M_METAL);
        part(gbase, 0, -.09f, .10f, 0, 0, 0, .045f, .11f, .06f, GUN, M_METAL);
        part(gbase, 0, .07f, -.02f, 0, 0, 0, .05f, .05f, .14f, GUN2, M_METAL);
        if (e.flashT > 0f) part(gbase, 0, .01f, -.72f, 0, 0, 45f, .13f, .13f, .14f, FLASHC, M_EMIT);
    }

    // ===================================================================
    //  First-person weapon
    // ===================================================================
    private void drawWeapon(float aimYaw, float aimPitch) {
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT);
        Matrix.multiplyMM(vp, 0, wproj, 0, view, 0);
        float moveAmt = Math.min(1f, Math.abs(moveX) + Math.abs(moveY));
        float rl = reloadLeft > 0f ? (float) Math.sin((1f - reloadLeft / RELOAD_TIME) * Math.PI) : 0f;
        float bobY = (float) Math.sin(walkPhase * 2f) * .010f * moveAmt;
        float bobX = (float) Math.cos(walkPhase) * .012f * moveAmt;
        Matrix.setIdentityM(wbase, 0);
        Matrix.translateM(wbase, 0, px, camY, pz);
        Matrix.rotateM(wbase, 0, (float) Math.toDegrees(aimYaw), 0, 1, 0);
        Matrix.rotateM(wbase, 0, (float) Math.toDegrees(aimPitch), 1, 0, 0);
        Matrix.translateM(wbase, 0, .24f + bobX, -.26f + bobY - rl * .22f - recoil * .02f, -.50f + recoil * .06f);
        Matrix.rotateM(wbase, 0, rl * 28f + recoil * 4f, 1, 0, 0);
        Matrix.rotateM(wbase, 0, -rl * 12f, 0, 0, 1);

        part(wbase, 0, 0, 0, 0, 0, 0, .075f, .105f, .46f, GUN, M_METAL);
        part(wbase, 0, .065f, -.02f, 0, 0, 0, .05f, .025f, .30f, GUN2, M_METAL);
        part(wbase, 0, .105f, -.04f, 0, 0, 0, .06f, .06f, .15f, GUN, M_METAL);
        part(wbase, 0, .105f, -.118f, 0, 0, 0, .045f, .045f, .006f, LENS, M_EMIT);
        part(wbase, 0, -.005f, -.33f, 0, 0, 0, .08f, .085f, .26f, FURN, M_WOOD);
        part(wbase, 0, .012f, -.56f, 0, 0, 0, .026f, .026f, .25f, METAL, M_METAL);
        part(wbase, 0, .012f, -.70f, 0, 0, 0, .04f, .04f, .07f, GUN2, M_METAL);
        part(wbase, 0, .045f, -.58f, 0, 0, 0, .012f, .05f, .012f, GUN2, M_METAL);
        part(wbase, 0, -.02f, .33f, 0, 0, 0, .06f, .13f, .24f, FURN, M_WOOD);
        part(wbase, 0, -.025f, .46f, 0, 0, 0, .065f, .15f, .03f, GUN2, M_METAL);
        part(wbase, 0, -.10f, .10f, -15f, 0, 0, .05f, .14f, .07f, GUN, M_METAL);
        part(wbase, 0, -.15f, -.06f, 8f, 0, 0, .045f, .20f, .09f, GUN, M_METAL);
        // hands and sleeves
        part(wbase, 0, -.115f, .10f, 0, 0, 0, .075f, .06f, .09f, SKINC, M_SKIN);
        part(wbase, .03f, -.17f, .30f, 25f, 0, 0, .085f, .085f, .34f, SLEEVE, M_CLOTH);
        part(wbase, -.01f, -.075f, -.34f, 0, 0, 0, .075f, .06f, .10f, SKINC, M_SKIN);
        part(wbase, -.07f, -.12f, -.16f, 12f, 22f, 0, .085f, .085f, .38f, SLEEVE, M_CLOTH);
        if (muzzleT > 0f) {
            part(wbase, 0, .012f, -.80f, 0, 0, flashRot, .15f, .15f, .02f, FLASHC, M_EMIT);
            part(wbase, 0, .012f, -.80f, 0, 0, flashRot + 45f, .15f, .15f, .02f, FLASHC, M_EMIT);
            part(wbase, 0, .012f, -.82f, 0, 0, 0, .04f, .04f, .18f, FLASHC, M_EMIT);
        }
    }

    // ===================================================================
    //  Simulation
    // ===================================================================
    private void update(float dt, long now) {
        // --- player movement (fixed: movement now matches camera direction) ---
        float fwd = -moveY, side = moveX;
        float sy = (float) Math.sin(yaw), cy = (float) Math.cos(yaw);
        float len = (float) Math.sqrt(fwd * fwd + side * side);
        if (len > .08f) walkPhase += dt * 10.5f;
        if (len > 1f) { fwd /= len; side /= len; }
        float speed = 4.4f;
        if (jumpHeight > 0f || jumpVelocity > 0f) {
            jumpHeight += jumpVelocity * dt;
            jumpVelocity -= 14.5f * dt;
            if (jumpHeight <= 0f) { jumpHeight = 0f; jumpVelocity = 0f; }
        }
        float vx = (-sy * fwd + cy * side) * speed * dt;
        float vz = (-cy * fwd - sy * side) * speed * dt;
        float nx = Math.max(-27f, Math.min(27f, px + vx));
        if (!blockedAt(nx, pz, .38f)) px = nx;
        float nz = Math.max(-56f, Math.min(27f, pz + vz));
        if (!blockedAt(px, nz, .38f)) pz = nz;

        // --- reload ---
        if (reloadLeft > 0f) {
            reloadLeft -= dt;
            if (reloadLeft <= 0f) {
                reloadLeft = 0f;
                int n = Math.min(30 - ammo, reserve);
                ammo += n;
                reserve -= n;
            }
        }
        // --- shooting ---
        if (firing && reloadLeft <= 0f && now - lastShot > 145_000_000L) {
            lastShot = now;
            if (ammo > 0) {
                ammo--;
                audio.playShot();
                recoil = 1f;
                muzzleT = .07f;
                flashRot = random.nextFloat() * 90f;
                shoot();
                kick = Math.min(.12f, kick + .014f);
                kickYaw += (random.nextFloat() - .5f) * .012f;
            } else reload();
        }

        // --- enemies ---
        for (Enemy e : enemies) {
            if (e.hp <= 0) { e.deadT += dt; continue; }
            e.hitT = Math.max(0f, e.hitT - dt * 4f);
            e.flashT = Math.max(0f, e.flashT - dt);
            float dx = px - e.x, dz = pz - e.z;
            float d = (float) Math.sqrt(dx * dx + dz * dz);
            e.yaw = (float) Math.atan2(dx, -dz);
            boolean los = hasLOS(e);
            e.moving = 0f;
            float step = dt * 2.45f;
            float ndx = dx / Math.max(.01f, d), ndz = dz / Math.max(.01f, d);
            if (d > (los ? 9f : 1.5f)) {
                moveEnemy(e, ndx * step, ndz * step, dt);
                e.moving = 1f;
            } else if (los && d > 1.5f) {
                float s = (float) Math.sin(gameTime * .9f + e.variant * 2f) * e.side;
                moveEnemy(e, -ndz * s * step * .8f, ndx * s * step * .8f, dt);
                e.moving = .7f;
            }
            if (e.moving > 0f) e.phase += dt * 8f;
            if (los && d < 22f && d > 1.2f && now - e.attack > 820_000_000L) {
                e.attack = now;
                e.flashT = .09f;
                if (random.nextFloat() < (d < 9f ? .62f : .38f)) {
                    health = Math.max(0, health - (d < 9f ? 8 : 5));
                    audio.playDamage();
                    damageFlash = 1f;
                }
            }
        }
        if (bombPlanted) {
            if (defusing && canDefuse()) {
                defuseProgress += dt;
                if (defuseProgress >= 3f) {
                    bombPlanted = false; defusing = false; bombDefused = true; roundWon = true;
                }
            } else {
                defusing = false;
                defuseProgress = 0f;
            }
            long left = 35 - (now - bombStart) / 1_000_000_000L;
            bombSeconds = Math.max(0, left);
            if (left <= 0 && !roundWon) { roundWon = true; audio.playExplosion(); }
        }
        if (health <= 0) dead = true;
        boolean allGone = true;
        for (Enemy e : enemies) if (e.hp > 0 || e.deadT < 2.5f) { allGone = false; break; }
        if (allGone && !bombPlanted && !roundWon) {
            enemies.clear();
            spawn();
            reserve = Math.min(180, reserve + 30);
        }
    }

    private void moveEnemy(Enemy e, float dx, float dz, float dt) {
        float nx = e.x + dx, nz = e.z + dz;
        boolean okX = !blockedAt(nx, e.z, .4f), okZ = !blockedAt(e.x, nz, .4f);
        if (okX) e.x = nx;
        if (okZ) e.z = nz;
        if (!okX && !okZ) {
            float sx = e.x + (-dz) * e.side * 1.5f, sz = e.z + dx * e.side * 1.5f;
            if (!blockedAt(sx, e.z, .4f)) e.x = sx;
            if (!blockedAt(e.x, sz, .4f)) e.z = sz;
            e.stuck += dt;
            if (e.stuck > 1.2f) { e.side = -e.side; e.stuck = 0f; }
        } else {
            e.stuck = Math.max(0f, e.stuck - dt);
        }
        e.x = Math.max(-27.5f, Math.min(27.5f, e.x));
        e.z = Math.max(-57f, Math.min(28f, e.z));
    }

    private void spark(float x, float y, float z, float r, float g, float b) {
        if (sparks.size() < 40) sparks.add(new float[]{x, y, z, 0f, r, g, b});
    }

    private void shoot() {
        float move = Math.min(1f, Math.abs(moveX) + Math.abs(moveY));
        float jitter = .004f + .02f * move;
        float ay = yaw + kickYaw + (random.nextFloat() - .5f) * jitter * 2f;
        float ap = pitch + kick + (random.nextFloat() - .5f) * jitter * 2f;
        float cp = (float) Math.cos(ap);
        float dx = -(float) Math.sin(ay) * cp, dy = (float) Math.sin(ap), dz = -(float) Math.cos(ay) * cp;
        float ox = px, oy = camY, oz = pz;
        float wallT = wallDist(ox, oy, oz, dx, dy, dz, 90f);
        Enemy best = null;
        float bestT = wallT;
        boolean head = false;
        float h2 = dx * dx + dz * dz;
        if (h2 > 1e-5f) {
            for (Enemy e : enemies) {
                if (e.hp <= 0) continue;
                float t = ((e.x - ox) * dx + (e.z - oz) * dz) / h2;
                if (t <= 0f || t >= bestT) continue;
                float cx = ox + dx * t - e.x, cz = oz + dz * t - e.z;
                if (cx * cx + cz * cz > .2f) continue;
                float y = oy + dy * t;
                if (y < 0f || y > 1.95f) continue;
                best = e; bestT = t; head = y > 1.5f;
            }
        }
        if (best != null) {
            best.hp -= head ? 100f : 34f;
            audio.playHit();
            best.hitT = 1f;
            hitMarker = .3f;
            spark(ox + dx * bestT, oy + dy * bestT, oz + dz * bestT, .9f, .05f, .03f);
            if (best.hp <= 0) { kills++; best.deadT = 0f; }
        } else if (wallT < 90f) {
            float t = wallT - .03f;
            spark(ox + dx * t, oy + dy * t, oz + dz * t, 1f, .75f, .35f);
        }
    }
}