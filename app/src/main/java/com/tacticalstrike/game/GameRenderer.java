package com.tacticalstrike.game;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import java.nio.*;
import java.util.*;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class GameRenderer implements GLSurfaceView.Renderer {
    volatile float moveX,moveY,yaw=0,pitch=0;
    volatile boolean firing=false,dead=false,bombPlanted=false,roundWon=false;
    volatile int health=100,ammo=30,reserve=90,kills=0;
    volatile long bombSeconds=35;
    private int program,posHandle,colorHandle,mvpHandle;
    private FloatBuffer cube;
    private final float[] proj=new float[16],view=new float[16],model=new float[16],mvp=new float[16];
    private long last=System.nanoTime(),lastShot=0;
    private long bombStart=0;
    private float px=0,pz=5;
    private final ArrayList<Enemy> enemies=new ArrayList<>();
    private final Random random=new Random(7);
    private static class Enemy {float x,z,hp=100; long attack; Enemy(float a,float b){x=a;z=b;}}
    private static final String V="attribute vec3 aPos; uniform mat4 uMVP; void main(){gl_Position=uMVP*vec4(aPos,1.0);}";
    private static final String F="precision mediump float; uniform vec4 uColor; void main(){gl_FragColor=uColor;}";

    @Override public void onSurfaceCreated(GL10 gl,EGLConfig config){
        GLES20.glClearColor(.34f,.48f,.58f,1);GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        int vs=shader(GLES20.GL_VERTEX_SHADER,V),fs=shader(GLES20.GL_FRAGMENT_SHADER,F);
        program=GLES20.glCreateProgram();GLES20.glAttachShader(program,vs);GLES20.glAttachShader(program,fs);GLES20.glLinkProgram(program);
        posHandle=GLES20.glGetAttribLocation(program,"aPos");mvpHandle=GLES20.glGetUniformLocation(program,"uMVP");colorHandle=GLES20.glGetUniformLocation(program,"uColor");
        float[] v={
        -.5f,-.5f,.5f, .5f,-.5f,.5f, .5f,.5f,.5f, -.5f,-.5f,.5f, .5f,.5f,.5f, -.5f,.5f,.5f,
        .5f,-.5f,-.5f, -.5f,-.5f,-.5f, -.5f,.5f,-.5f, .5f,-.5f,-.5f, -.5f,.5f,-.5f, .5f,.5f,-.5f,
        -.5f,-.5f,-.5f, -.5f,-.5f,.5f, -.5f,.5f,.5f, -.5f,-.5f,-.5f, -.5f,.5f,.5f, -.5f,.5f,-.5f,
        .5f,-.5f,.5f, .5f,-.5f,-.5f, .5f,.5f,-.5f, .5f,-.5f,.5f, .5f,.5f,-.5f, .5f,.5f,.5f,
        -.5f,.5f,.5f, .5f,.5f,.5f, .5f,.5f,-.5f, -.5f,.5f,.5f, .5f,.5f,-.5f, -.5f,.5f,-.5f,
        -.5f,-.5f,-.5f, .5f,-.5f,-.5f, .5f,-.5f,.5f, -.5f,-.5f,-.5f, .5f,-.5f,.5f, -.5f,-.5f,.5f};
        cube=ByteBuffer.allocateDirect(v.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();cube.put(v).position(0);
        spawn();
    }
    private int shader(int type,String src){int s=GLES20.glCreateShader(type);GLES20.glShaderSource(s,src);GLES20.glCompileShader(s);return s;}
    @Override public void onSurfaceChanged(GL10 gl,int w,int h){GLES20.glViewport(0,0,w,h);Matrix.perspectiveM(proj,0,70,(float)w/h,.1f,100f);}
    public void setMove(float x,float y){moveX=x;moveY=y;}
    public void look(float x,float y){yaw-=x;pitch=Math.max(-1.1f,Math.min(1.1f,pitch+y));}
    public void setFire(boolean f){firing=f;}
    public void reload(){if(ammo<30&&reserve>0){int n=Math.min(30-ammo,reserve);ammo+=n;reserve-=n;}}
    public boolean canPlant(){float dx=px, dz=pz+22;return !bombPlanted&&!roundWon&&dx*dx+dz*dz<20.25f;}
    public void plantBomb(){if(canPlant()){bombPlanted=true;bombStart=System.nanoTime();bombSeconds=35;}}
    public void restart(){health=100;ammo=30;reserve=90;kills=0;px=0;pz=5;dead=false;bombPlanted=false;roundWon=false;bombSeconds=35;enemies.clear();spawn();}
    private void spawn(){for(int i=0;i<6;i++)enemies.add(new Enemy((random.nextFloat()-.5f)*18,-8-random.nextFloat()*22));}
    @Override public void onDrawFrame(GL10 gl){
        long now=System.nanoTime();float dt=Math.min(.05f,(now-last)/1e9f);last=now;
        if(!dead&&!roundWon)update(dt,now);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);
        float cy=(float)Math.cos(yaw),sy=(float)Math.sin(yaw);
        float fx=-sy*(float)Math.cos(pitch),fy=(float)Math.sin(pitch),fz=-cy*(float)Math.cos(pitch);
        Matrix.setLookAtM(view,0,px,1.65f,pz,px+fx,1.65f+fy,pz+fz,0,1,0);
        drawBox(0,-.18f,-10,32,.3f,55,new float[]{.22f,.28f,.25f,1});
        for(int i=-2;i<=2;i++)drawBox(i*5,.01f,-12,.07f,.02f,48,new float[]{.55f,.52f,.39f,1});
        for(int i=0;i<12;i++){float z=-4-(i/3)*10;float x=(i%3-1)*6.5f;drawBox(x,.8f,z,2.1f,1.6f,1.4f,new float[]{.28f,.32f,.31f,1});}
        // Bomb site A: yellow perimeter and central marker
        drawBox(0,.015f,-22,7,.025f,.12f,new float[]{.95f,.72f,.08f,1});
        drawBox(0,.015f,-18.5f,7,.025f,.12f,new float[]{.95f,.72f,.08f,1});
        drawBox(-3.5f,.015f,-20.25f,.12f,.025f,3.6f,new float[]{.95f,.72f,.08f,1});
        drawBox(3.5f,.015f,-20.25f,.12f,.025f,3.6f,new float[]{.95f,.72f,.08f,1});
        drawBox(0,.12f,-20.25f,1.1f,.2f,1.1f,new float[]{.75f,.48f,.12f,1});
        if(bombPlanted)drawBox(0,.35f,-20.25f,.42f,.35f,.42f,new float[]{.9f,.12f,.06f,1});
        for(Enemy e:enemies)if(e.hp>0){drawBox(e.x,.95f,e.z,.72f,1.9f,.62f,new float[]{.65f,.12f,.10f,1});drawBox(e.x,2.05f,e.z,.48f,.48f,.48f,new float[]{.72f,.48f,.35f,1});}
        drawBox(px+fx*.55f+.34f,.95f,pz+fz*.55f,.22f,.22f,.9f,new float[]{.12f,.13f,.14f,1});
        drawBox(px+fx*.55f+.34f,1.09f,pz+fz*.55f-.12f,.12f,.12f,.5f,new float[]{.06f,.06f,.07f,1});
    }
    private void update(float dt,long now){
        float speed=4.2f;float forward=-moveY,side=moveX;
        px+=(float)(Math.cos(yaw)*side+Math.sin(yaw)*forward)*speed*dt;
        pz+=(float)(Math.sin(yaw)*side-Math.cos(yaw)*forward)*speed*dt;
        px=Math.max(-14,Math.min(14,px));pz=Math.max(-30,Math.min(12,pz));
        if(firing&&now-lastShot>145_000_000L){lastShot=now;if(ammo>0) {ammo--;shoot();}}
        for(Enemy e:enemies)if(e.hp>0){
            float dx=px-e.x,dz=pz-e.z,d=(float)Math.sqrt(dx*dx+dz*dz);
            if(d>1.5f){e.x+=dx/d*dt*1.05f;e.z+=dz/d*dt*1.05f;}
            else if(now-e.attack>900_000_000L){e.attack=now;health=Math.max(0,health-8);}
        }
        if(bombPlanted){
            long left=35-(now-bombStart)/1_000_000_000L;
            bombSeconds=Math.max(0,left);
            if(left<=0)roundWon=true;
        }
        if(health<=0)dead=true;
        int alive=0;for(Enemy e:enemies)if(e.hp>0)alive++;
        if(alive==0&&!bombPlanted&&!roundWon){spawn();reserve=Math.min(180,reserve+30);}
    }
    private void shoot(){
        float fx=-(float)Math.sin(yaw),fz=-(float)Math.cos(yaw);
        Enemy best=null;float bestD=100;
        for(Enemy e:enemies)if(e.hp>0){float dx=e.x-px,dz=e.z-pz;float d=(float)Math.sqrt(dx*dx+dz*dz);float dot=(dx*fx+dz*fz)/Math.max(.001f,d);float cross=Math.abs(dx*fz-dz*fx)/Math.max(.001f,d);if(dot>.1f&&cross<.8f&&d<bestD){best=e;bestD=d;}}
        if(best!=null){best.hp-=50;if(best.hp<=0)kills++;}
    }
    private void drawBox(float x,float y,float z,float sx,float sy,float sz,float[] color){
        Matrix.setIdentityM(model,0);Matrix.translateM(model,0,x,y,z);Matrix.scaleM(model,0,sx,sy,sz);
        Matrix.multiplyMM(mvp,0,view,0,model,0);float[] out=new float[16];Matrix.multiplyMM(out,0,proj,0,mvp,0);
        GLES20.glUseProgram(program);GLES20.glUniformMatrix4fv(mvpHandle,1,false,out,0);GLES20.glUniform4fv(colorHandle,1,color,0);
        GLES20.glEnableVertexAttribArray(posHandle);GLES20.glVertexAttribPointer(posHandle,3,GLES20.GL_FLOAT,false,0,cube);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,36);GLES20.glDisableVertexAttribArray(posHandle);
    }
}
