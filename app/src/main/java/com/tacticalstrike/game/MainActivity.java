package com.tacticalstrike.game;

import android.app.Activity;
import android.os.Bundle;
import android.view.*;
import android.widget.FrameLayout;
import android.graphics.*;
import android.content.Context;

public class MainActivity extends Activity {
    private GameRenderer game;
    private ControlView controls;
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setSystemUiVisibility(5894|1024|512|4096);
        FrameLayout root=new FrameLayout(this);
        game=new GameRenderer();
        android.opengl.GLSurfaceView gl=new android.opengl.GLSurfaceView(this);
        gl.setEGLContextClientVersion(2);
        gl.setRenderer(game);
        gl.setRenderMode(android.opengl.GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        root.addView(gl);
        controls=new ControlView(this,game);
        root.addView(controls);
        setContentView(root);
    }

    static class ControlView extends View {
        final GameRenderer game; final Paint p=new Paint(3);
        float sx,sy,lastX,lastY; boolean move,look,shoot;
        ControlView(Context c,GameRenderer g){super(c);game=g;setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        void circle(Canvas c,float x,float y,float r,int color){p.setColor(color);p.setStyle(Paint.Style.FILL);c.drawCircle(x,y,r,p);p.setColor(0x99ffffff);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);c.drawCircle(x,y,r,p);p.setStyle(Paint.Style.FILL);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c); float w=getWidth(),h=getHeight();
            p.setColor(0x99ffffff);p.setTextSize(25);p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
            c.drawText("DUST FRONT  •  TACTICAL FPS",24,36,p);
            p.setTextSize(20);c.drawText("MOVE",75,h-145,p);c.drawText("AIM",w*.52f,h-145,p);
            circle(c,105,h-95,54,0x4433aaff);circle(c,w-105,h-105,55,0x66ff5533);
            p.setColor(Color.WHITE);p.setTextSize(22);c.drawText("FIRE",w-132,h-98,p);
            p.setTextSize(18);c.drawText("RELOAD",w-130,55,p);
            c.drawText("HP "+game.health+"   AMMO "+game.ammo+"/"+game.reserve+"   KILLS "+game.kills,24,70,p);
            // Minimal tactical reticle and health bar
            float cx=w*.5f,cy=h*.5f;
            p.setColor(0xeaffffff);p.setStrokeWidth(2.5f);c.drawLine(cx-13,cy,cx-4,cy,p);c.drawLine(cx+4,cy,cx+13,cy,p);c.drawLine(cx,cy-13,cx,cy-4,p);c.drawLine(cx,cy+4,cx,cy+13,p);
            p.setStyle(Paint.Style.FILL);p.setColor(0xaa111111);c.drawRoundRect(24,82,184,94,6,6,p);
            p.setColor(game.health>35?0xff42cf78:0xffe34c45);c.drawRoundRect(24,82,24+160*Math.max(0,game.health)/100f,94,6,6,p);
            if(game.bombPlanted){p.setColor(0xffffcc55);p.setTextSize(24);c.drawText("BOMB: "+game.bombSeconds+"s",w*.43f,70,p);}
            else if(game.canPlant()){p.setColor(0xffffdd66);p.setTextSize(22);c.drawText("BOMB SITE — TAP PLANT",w*.38f,70,p);}
            else {p.setColor(0xffeeeeee);p.setTextSize(18);c.drawText("A LONG  •  MID  •  B TUNNELS",w*.40f,70,p);}
            if(game.canPlant()||game.bombPlanted){
                p.setColor(0xddbb7700);p.setStyle(Paint.Style.FILL);c.drawRoundRect(w-205,h-220,w-25,h-160,18,18,p);
                p.setColor(Color.WHITE);p.setTextSize(22);c.drawText(game.bombPlanted?"PLANTED":"PLANT",w-177,h-180,p);
            }
            if(game.roundWon){p.setTextSize(42);p.setColor(Color.GREEN);c.drawText("BOMB DETONATED — ROUND WON",w*.20f,h*.48f,p);c.drawText("TAP TO RESTART",w*.38f,h*.58f,p);}
            if(game.dead){p.setTextSize(42);p.setColor(Color.RED);c.drawText("YOU ARE DOWN — TAP TO RESTART",w*.23f,h*.48f,p);}
            postInvalidateDelayed(100);
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e){
            float x=e.getX(),y=e.getY(); int a=e.getActionMasked();
            if(a==MotionEvent.ACTION_DOWN){
                sx=lastX=x;sy=lastY=y;
                if((game.roundWon||game.dead)){game.restart();invalidate();return true;}
                if(game.canPlant()&&x>getWidth()-220&&x<getWidth()-15&&y>getHeight()-235&&y<getHeight()-145){game.plantBomb();invalidate();return true;}
                if(x>getWidth()*.78f && y>getHeight()*.72f){game.setFire(true);shoot=true;}
                else if(x>getWidth()*.78f && y<getHeight()*.25f){game.reload();}
                else if(x<getWidth()*.35f){move=true;game.setMove(0,0);}
                else {look=true;}
                return true;
            }
            if(a==MotionEvent.ACTION_MOVE){
                float dx=x-lastX,dy=y-lastY;
                if(move){float mx=(x-sx)/65f,my=(y-sy)/65f;float len=(float)Math.sqrt(mx*mx+my*my);if(len>1){mx/=len;my/=len;}game.setMove(mx,my);}
                if(look)game.look(dx*.006f,dy*.006f);
                lastX=x;lastY=y;invalidate();return true;
            }
            if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){
                if(move)game.setMove(0,0);if(shoot)game.setFire(false);
                move=look=shoot=false;invalidate();return true;
            }
            return true;
        }
    }
}
