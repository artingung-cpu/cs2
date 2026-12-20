package com.tacticalstrike.game;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.egl.EGLDisplay;

public class MainActivity extends Activity {
    private GameRenderer game;
    private ControlView controls;
    private GLSurfaceView gl;
    private GameAudio audio;

    /** Picks 4x MSAA + 8-bit stencil when the device supports it, falling back gracefully. */
    static class Chooser implements GLSurfaceView.EGLConfigChooser {
        @Override public EGLConfig chooseConfig(EGL10 egl, EGLDisplay display) {
            int[][] attempts = {
                    {0x3024, 8, 0x3023, 8, 0x3022, 8, 0x3025, 16, 0x3026, 8, 0x3040, 4, 0x3032, 1, 0x3031, 4, 0x3038},
                    {0x3024, 8, 0x3023, 8, 0x3022, 8, 0x3025, 16, 0x3026, 8, 0x3040, 4, 0x3032, 1, 0x3031, 2, 0x3038},
                    {0x3024, 8, 0x3023, 8, 0x3022, 8, 0x3025, 16, 0x3026, 8, 0x3040, 4, 0x3038},
                    {0x3024, 8, 0x3023, 8, 0x3022, 8, 0x3025, 16, 0x3040, 4, 0x3038}};
            for (int[] a : attempts) {
                int[] num = new int[1];
                if (egl.eglChooseConfig(display, a, null, 0, num) && num[0] > 0) {
                    EGLConfig[] cfgs = new EGLConfig[1];
                    if (egl.eglChooseConfig(display, a, cfgs, 1, num) && cfgs[0] != null) return cfgs[0];
                }
            }
            throw new IllegalArgumentException("No suitable EGL config");
        }
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setSystemUiVisibility(5894 | 1024 | 512 | 4096);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this);
        audio = new GameAudio();
        game = new GameRenderer(audio);
        gl = new GLSurfaceView(this);
        gl.setEGLContextClientVersion(2);
        gl.setEGLConfigChooser(new Chooser());
        gl.setRenderer(game);
        gl.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        root.addView(gl);
        controls = new ControlView(this, game);
        root.addView(controls);
        setContentView(root);
    }

    @Override protected void onPause() { super.onPause(); if (gl != null) gl.onPause(); }
    @Override protected void onResume() { super.onResume(); if (gl != null) gl.onResume(); }

    static class ControlView extends View {
        final GameRenderer game;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        RadialGradient vig, dmg;
        int movePtr = -1, lookPtr = -1, firePtr = -1;
        float msx, msy, llx, lly;

        ControlView(Context c, GameRenderer g) {
            super(c);
            game = g;
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            float r = Math.max(w, h);
            vig = new RadialGradient(w / 2f, h / 2f, r * .75f, new int[]{0x00000000, 0x00000000, 0x66000000},
                    new float[]{0f, .55f, 1f}, Shader.TileMode.CLAMP);
            dmg = new RadialGradient(w / 2f, h / 2f, r * .7f, new int[]{0x00ff0000, 0x00ff0000, 0xffff0000},
                    new float[]{0f, .45f, 1f}, Shader.TileMode.CLAMP);
        }

        void circle(Canvas c, float x, float y, float r, int color) {
            p.setShader(null);
            p.setColor(color);
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(x, y, r, p);
            p.setColor(0x99ffffff);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3);
            c.drawCircle(x, y, r, p);
            p.setStyle(Paint.Style.FILL);
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth(), h = getHeight();
            // screen vignette + damage flash
            if (vig != null) {
                p.setStyle(Paint.Style.FILL);
                p.setShader(vig);
                c.drawRect(0, 0, w, h, p);
                float df = game.damageFlash;
                if (df > 0f) {
                    p.setShader(dmg);
                    p.setAlpha((int) (210 * Math.min(1f, df)));
                    c.drawRect(0, 0, w, h, p);
                }
                p.setShader(null);
                p.setAlpha(255);
            }
            p.setColor(0x99ffffff);
            p.setTextSize(25);
            p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            c.drawText("DUST FRONT  •  TACTICAL FPS", 24, 36, p);
            p.setTextSize(20);
            c.drawText("MOVE", 75, h - 145, p);
            c.drawText("AIM", w * .52f, h - 145, p);
            circle(c, 105, h - 95, 54, 0x4433aaff);
            circle(c, w - 105, h - 105, 55, 0x66ff5533);
            circle(c, w - 235, h - 105, 48, 0x6655bbff);
            p.setColor(Color.WHITE);
            p.setTextSize(20);
            c.drawText("JUMP", w - 268, h - 98, p);
            p.setColor(Color.WHITE);
            p.setTextSize(22);
            c.drawText("FIRE", w - 132, h - 98, p);
            p.setTextSize(18);
            c.drawText("RELOAD", w - 130, 55, p);
            c.drawText("HP " + game.health + "   AMMO " + game.ammo + "/" + game.reserve + "   KILLS " + game.kills, 24, 70, p);
            if (game.reloadLeft > 0f) {
                p.setColor(0xffffcc55);
                p.setTextSize(22);
                c.drawText("RELOADING...", w * .5f - 70, h * .62f, p);
            }
            // reticle
            float cx = w * .5f, cy = h * .5f;
            p.setColor(0xeaffffff);
            p.setStrokeWidth(2.5f);
            c.drawLine(cx - 13, cy, cx - 4, cy, p);
            c.drawLine(cx + 4, cy, cx + 13, cy, p);
            c.drawLine(cx, cy - 13, cx, cy - 4, p);
            c.drawLine(cx, cy + 4, cx, cy + 13, p);
            // hit marker
            if (game.hitMarker > 0f) {
                p.setColor(0xffff4444);
                p.setStrokeWidth(3.5f);
                c.drawLine(cx - 11, cy - 11, cx - 5, cy - 5, p);
                c.drawLine(cx + 11, cy - 11, cx + 5, cy - 5, p);
                c.drawLine(cx - 11, cy + 11, cx - 5, cy + 5, p);
                c.drawLine(cx + 11, cy + 11, cx + 5, cy + 5, p);
            }
            // health bar
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xaa111111);
            c.drawRoundRect(24, 82, 184, 94, 6, 6, p);
            p.setColor(game.health > 35 ? 0xff42cf78 : 0xffe34c45);
            c.drawRoundRect(24, 82, 24 + 160 * Math.max(0, game.health) / 100f, 94, 6, 6, p);
            if (game.bombPlanted) {
                p.setColor(0xffffcc55);
                p.setTextSize(24);
                c.drawText("BOMB: " + game.bombSeconds + "s", w * .43f, 70, p);
                if (game.canDefuse()) {
                    p.setColor(0xff66e6ff);
                    p.setTextSize(18);
                    c.drawText("HOLD DEFUSE", w * .43f, 98, p);
                    p.setColor(0xff66e6ff);
                    c.drawRoundRect(w - 205, h - 220, w - 25, h - 160, 18, 18, p);
                    p.setColor(Color.BLACK);
                    c.drawText("DEFUSE " + (int)(game.defuseProgress / 3f * 100f) + "%", w - 193, h - 180, p);
                }
            } else if (game.canPlant()) {
                p.setColor(0xffffdd66);
                p.setTextSize(22);
                c.drawText("BOMB SITE — TAP PLANT", w * .38f, 70, p);
            } else {
                p.setColor(0xffeeeeee);
                p.setTextSize(18);
                c.drawText("A LONG  •  MID  •  B TUNNELS", w * .40f, 70, p);
            }
            if (game.canPlant() || game.canDefuse()) {
                p.setColor(game.canDefuse() ? 0xdd168c9b : 0xddbb7700);
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(w - 205, h - 220, w - 25, h - 160, 18, 18, p);
                p.setColor(Color.WHITE);
                p.setTextSize(22);
                c.drawText(game.canDefuse() ? "DEFUSE" : "PLANT", w - 177, h - 180, p);
                if (game.canDefuse()) {
                    p.setTextSize(14);
                    c.drawText((int)(game.defuseProgress / 3f * 100f) + "%", w - 118, h - 188, p);
                }
            }
            if (game.roundWon) {
                p.setTextSize(42);
                p.setColor(Color.GREEN);
                c.drawText(game.bombDefused ? "BOMB DEFUSED — ROUND WON" : "BOMB DETONATED — ROUND WON", w * .20f, h * .48f, p);
                c.drawText("TAP TO RESTART", w * .38f, h * .58f, p);
            }
            if (game.dead) {
                p.setTextSize(42);
                p.setColor(Color.RED);
                c.drawText("YOU ARE DOWN — TAP TO RESTART", w * .23f, h * .48f, p);
            }
            postInvalidateDelayed(33);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            int idx = e.getActionIndex();
            float w = getWidth(), h = getHeight();
            switch (a) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_POINTER_DOWN: {
                    int id = e.getPointerId(idx);
                    float x = e.getX(idx), y = e.getY(idx);
                    if (game.roundWon || game.dead) { game.restart(); return true; }
                    if (x > w - 295 && x < w - 175 && y > h - 165 && y < h - 45) {
                        game.jump();
                    } else if (game.canDefuse() && x > w - 220 && x < w - 15 && y > h - 235 && y < h - 145) {
                        game.setDefusing(true);
                    } else if (game.canPlant() && x > w - 220 && x < w - 15 && y > h - 235 && y < h - 145) {
                        game.plantBomb();
                    } else if (x > w * .78f && y > h * .72f && firePtr < 0) {
                        firePtr = id;
                        game.setFire(true);
                    } else if (x > w * .78f && y < h * .25f) {
                        game.reload();
                    } else if (x < w * .35f && movePtr < 0) {
                        movePtr = id; msx = x; msy = y;
                        game.setMove(0, 0);
                    } else if (lookPtr < 0) {
                        lookPtr = id; llx = x; lly = y;
                    }
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    for (int i = 0; i < e.getPointerCount(); i++) {
                        int id = e.getPointerId(i);
                        float x = e.getX(i), y = e.getY(i);
                        if (id == movePtr) {
                            float mx = (x - msx) / 65f, my = (y - msy) / 65f;
                            float len = (float) Math.sqrt(mx * mx + my * my);
                            if (len > 1) { mx /= len; my /= len; }
                            game.setMove(mx, my);
                        } else if (id == lookPtr) {
                            game.look((x - llx) * .006f, (y - lly) * .006f);
                            llx = x; lly = y;
                        }
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_POINTER_UP: {
                    int id = e.getPointerId(idx);
                    if (id == movePtr) { movePtr = -1; game.setMove(0, 0); }
                    if (id == lookPtr) lookPtr = -1;
                    if (id == firePtr) { firePtr = -1; game.setFire(false); }
                    game.setDefusing(false);
                    return true;
                }
                case MotionEvent.ACTION_CANCEL: {
                    movePtr = lookPtr = firePtr = -1;
                    game.setMove(0, 0);
                    game.setFire(false);
                    game.setDefusing(false);
                    return true;
                }
                default:
                    return true;
            }
        }
    }
}