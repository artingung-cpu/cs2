package com.tacticalstrike.game;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import java.nio.*;
import java.util.*;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Original Dust2-inspired mobile FPS environment.
 * Stylized geometry is used instead of copyrighted Counter-Strike map assets.
 */
public class GameRenderer implements GLSurfaceView.Renderer {
    volatile float moveX,moveY,yaw=0,pitch=0;
    volatile boolean firing=false,dead=false,bombPlanted=false,roundWon=false;
    volatile int health=100,ammo=30,reserve=90,kills=0;
    volatile long bombSeconds=35;
    private int program,posHandle,colorHandle,mvpHandle,modelHandle,cameraHandle,timeHandle,materialHandle;
    private FloatBuffer cube;
    private final float[] proj=new float[16],view=new float[16],model=new float[16],mvp=new float[16],out=new float[16];
    private long last=System.nanoTime(),lastShot=0,bombStart=0;
    private float gameTime=0f,recoil=0f,walkPhase=0f,reloadAnim=0f;
    private float px=0,pz=5,bombX=-12,bombZ=-28;
    private final ArrayList<Enemy> enemies=new ArrayList<>();
    private final Random random=new Random(7);
    private static class Enemy {float x,z,hp=100,yaw;long attack;boolean muzzle;Enemy(float a,float b){x=a;z=b;}}
    private static final float[] SAND={.66f,.52f,.34f,1}, SAND_L={.78f,.65f,.46f,1},
        SAND_D={.47f,.36f,.25f,1}, STONE={.39f,.39f,.36f,1},
        METAL={.16f,.18f,.19f,1}, WOOD={.39f,.25f,.13f,1};
    private static final String V="attribute vec3 aPos; uniform mat4 uMVP; uniform mat4 uModel; varying vec3 vWorld; varying vec3 vNormal; void main(){vec4 world=uModel*vec4(aPos,1.0);vWorld=world.xyz;vNormal=normalize(mat3(uModel)*aPos);gl_Position=uMVP*vec4(aPos,1.0);}";
    private static final String F=
        "precision mediump float; varying vec3 vWorld; varying vec3 vNormal; uniform vec4 uColor; uniform vec3 uCamera; uniform float uTime; uniform float uMaterial;"+
        "float hash(vec3 p){p=fract(p*.3183099+vec3(.1,.17,.13));p*=17.0;return fract(p.x*p.y*p.z*(p.x+p.y+p.z));}"+
        "float noise(vec3 p){vec3 i=floor(p),f=fract(p);f=f*f*(3.0-2.0*f);return mix(mix(mix(hash(i),hash(i+vec3(1,0,0)),f.x),mix(hash(i+vec3(0,1,0)),hash(i+vec3(1,1,0)),f.x),f.y),mix(mix(hash(i+vec3(0,0,1)),hash(i+vec3(1,0,1)),f.x),mix(hash(i+vec3(0,1,1)),hash(i+vec3(1,1,1)),f.x),f.y),f.z);}"+
        "void main(){vec3 p=vWorld;float n=noise(p*3.1)*.16+noise(p*15.0)*.055;float grain=sin((p.x+p.z*1.7)*31.0)*.025;"+
        "float mortar=step(.965,fract(p.x*.72))*0.10+step(.965,fract(p.y*.72))*0.06;"+
        "if(uMaterial<.5){n+=grain-mortar;}else if(uMaterial<1.5){n+=noise(p*1.7)*.10+grain*.5;}else if(uMaterial<2.5){n+=sin(p.z*48.0)*.09+noise(p*8.0)*.06;}else{n+=noise(p*27.0)*.12;}"+
        "vec3 N=normalize(vNormal);vec3 L=normalize(vec3(-.45,.82,.34));float diff=max(dot(N,L),0.0);float light=.43+diff*.72;"+
        "float dist=length(uCamera-vWorld);float fog=smoothstep(27.0,66.0,dist);vec3 tex=uColor.rgb*(1.0+n);tex*=light;"+
        "vec3 fogColor=vec3(.57,.63,.66);vec3 finalColor=mix(tex,fogColor,fog*.72);float pulse=.012*sin(uTime*1.7+p.x*.2);finalColor+=pulse;gl_FragColor=vec4(finalColor,uColor.a);}";

    @Override public void onSurfaceCreated(GL10 gl,EGLConfig config){
        GLES20.glClearColor(.48f,.62f,.72f,1);GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glEnable(GLES20.GL_CULL_FACE);GLES20.glCullFace(GLES20.GL_BACK);
        int vs=shader(GLES20.GL_VERTEX_SHADER,V),fs=shader(GLES20.GL_FRAGMENT_SHADER,F);
        program=GLES20.glCreateProgram();GLES20.glAttachShader(program,vs);GLES20.glAttachShader(program,fs);GLES20.glLinkProgram(program);
        posHandle=GLES20.glGetAttribLocation(program,"aPos");mvpHandle=GLES20.glGetUniformLocation(program,"uMVP");colorHandle=GLES20.glGetUniformLocation(program,"uColor");modelHandle=GLES20.glGetUniformLocation(program,"uModel");cameraHandle=GLES20.glGetUniformLocation(program,"uCamera");timeHandle=GLES20.glGetUniformLocation(program,"uTime");materialHandle=GLES20.glGetUniformLocation(program,"uMaterial");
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
    @Override public void onSurfaceChanged(GL10 gl,int w,int h){GLES20.glViewport(0,0,w,h);Matrix.perspectiveM(proj,0,68,(float)w/h,.1f,130f);}
    public void setMove(float x,float y){moveX=x;moveY=y;}
    public void look(float x,float y){yaw-=x;pitch=Math.max(-1.05f,Math.min(1.05f,pitch+y));}
    public void setFire(boolean f){firing=f;}
    public void reload(){if(ammo<30&&reserve>0){int n=Math.min(30-ammo,reserve);ammo+=n;reserve-=n;reloadAnim=1f;}}
    public boolean canPlant(){float ax=px+12,az=pz+28,bx=px-14,bz=pz+32;return !bombPlanted&&!roundWon&&(ax*ax+az*az<12.25f||bx*bx+bz*bz<12.25f);}
    public void plantBomb(){if(canPlant()){float ax=px+12,az=pz+28,bx=px-14,bz=pz+32;if(ax*ax+az*az<bx*bx+bz*bz){bombX=-12;bombZ=-28;}else{bombX=14;bombZ=-32;}bombPlanted=true;bombStart=System.nanoTime();bombSeconds=35;}}
    public void restart(){health=100;ammo=30;reserve=90;kills=0;px=0;pz=5;dead=false;bombPlanted=false;roundWon=false;bombSeconds=35;enemies.clear();spawn();}
    private void spawn(){for(int i=0;i<7;i++)enemies.add(new Enemy((random.nextFloat()-.5f)*22,-10-random.nextFloat()*26));}

    @Override public void onDrawFrame(GL10 gl){
        long now=System.nanoTime();float dt=Math.min(.05f,(now-last)/1e9f);last=now;gameTime+=dt;recoil=Math.max(0f,recoil-dt*5.8f);reloadAnim=Math.max(0f,reloadAnim-dt*1.65f);
        if(!dead&&!roundWon)update(dt,now);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);
        float cp=(float)Math.cos(pitch),sp=(float)Math.sin(pitch),cy=(float)Math.cos(yaw),sy=(float)Math.sin(yaw);
        float fx=-sy*cp,fy=sp,fz=-cy*cp;
        Matrix.setLookAtM(view,0,px,1.68f,pz,px+fx,1.68f+fy,pz+fz,0,1,0);
        drawMap();
        for(Enemy e:enemies)if(e.hp>0)drawEnemy(e);
        drawRifle(fx,fy,fz);
    }

    /** Long A, central mid, catwalk, and B-tunnel lanes with sandstone architecture. */
    private void drawMap(){
        drawBox(0,-.22f,-10,38,.42f,58,new float[]{.43f,.39f,.31f,1});
        // Perimeter walls and skyline
        drawBox(-18,2,-10,1.1f,4.2f,58,SAND_D);drawBox(18,2,-10,1.1f,4.2f,58,SAND_D);
        drawBox(0,2,-39,38,4.2f,1.1f,SAND_D);drawBox(0,2,19,38,4.2f,1.1f,SAND_D);
        // Long A corridor: parallel walls, parapets and stacked battlements
        drawBox(-12,1.5f,-15,1.0f,3,28,SAND);drawBox(-7.3f,1.5f,-15,1.0f,3,28,SAND_L);
        drawBox(-12,3.2f,-15,1.35f,.35f,28,SAND_D);drawBox(-7.3f,3.2f,-15,1.35f,.35f,28,SAND_D);
        for(int i=0;i<7;i++){drawBox(-12,4.0f,-27+i*3.8f,1.35f,.5f,1.1f,SAND_L);drawBox(-7.3f,4.0f,-27+i*3.8f,1.35f,.5f,1.1f,SAND_L);}
        // Mid lane, mid doors and connector cover
        drawBox(0,1.6f,-15,1.0f,3.2f,25,SAND_D);drawBox(5.8f,1.6f,-15,1.0f,3.2f,25,SAND);
        drawBox(2.9f,2.9f,-26,7.8f,.55f,1.0f,SAND_L);
        drawBox(2.9f,2.9f,-5,7.8f,.55f,1.0f,SAND_L);
        // B tunnels: shaded-looking sandstone corridor, pillars and arch lintels
        drawBox(11.5f,1.5f,-20,1.0f,3,23,SAND_D);drawBox(16.2f,1.5f,-20,1.0f,3,23,SAND);
        drawBox(13.85f,3.15f,-20,5.7f,.55f,23,SAND_D);
        for(int i=0;i<5;i++){float z=-29+i*4.4f;drawBox(11.9f,1.5f,z,.45f,3.1f,.65f,SAND_L);drawBox(15.8f,1.5f,z,.45f,3.1f,.65f,SAND_L);}
        // Arch-like gate at tunnel entrance
        drawBox(13.9f,3.4f,-8,5.6f,.7f,.8f,SAND_L);drawBox(11.4f,1.7f,-8,.55f,3.4f,.8f,SAND_L);drawBox(16.4f,1.7f,-8,.55f,3.4f,.8f,SAND_L);
        // A site platform and cover crates
        drawBox(-12, .08f,-28,8,.16f,8,new float[]{.53f,.47f,.36f,1});
        drawCrate(-14,.85f,-27,1.8f,1.7f,1.8f);drawCrate(-9.8f,.65f,-30,1.4f,1.3f,1.4f);
        // B site platform, columns and crates
        drawBox(14,.08f,-32,8,.16f,8,new float[]{.53f,.47f,.36f,1});
        drawBox(10.5f,2.0f,-34,.7f,4,.7f,SAND_L);drawBox(17.5f,2.0f,-34,.7f,4,.7f,SAND_L);
        drawCrate(13,.8f,-29,1.8f,1.6f,1.8f);drawCrate(16,.65f,-36,1.5f,1.3f,1.5f);
        // Mid boxes and low cover
        drawCrate(2,.65f,-12,2.4f,1.3f,1.5f);drawCrate(7,.55f,-18,2,1.1f,1.4f);
        // Scattered stone trim gives walls readable depth
        for(int i=0;i<9;i++){float z=-34+i*5.2f;drawBox(-17.35f,1.0f,z,.12f,.18f,2.2f,SAND_L);drawBox(17.35f,1.0f,z,.12f,.18f,2.2f,SAND_L);}
        // Bomb sites marked by painted yellow boundary lines
        siteMark(-12,-28);siteMark(14,-32);
        if(bombPlanted)drawBox(bombX,.42f,bombZ,.42f,.42f,.42f,new float[]{.95f,.08f,.04f,1});
    }
    private void siteMark(float x,float z){
        float[] yellow={.95f,.72f,.08f,1};
        drawBox(x,.025f,z-3.1f,4.2f,.035f,.09f,yellow);drawBox(x,.025f,z+3.1f,4.2f,.035f,.09f,yellow);
        drawBox(x-2.05f,.025f,z,.09f,.035f,6.2f,yellow);drawBox(x+2.05f,.025f,z,.09f,.035f,6.2f,yellow);
    }
    private void drawCrate(float x,float y,float z,float sx,float sy,float sz){
        drawBox(x,y,z,sx,sy,sz,WOOD);
        drawBox(x,y+sy*.28f,z-sz*.505f,sx*.88f,.09f,.035f,new float[]{.62f,.43f,.23f,1});
        drawBox(x-sx*.28f,y,z-sz*.51f,.09f,sy*.85f,.035f,new float[]{.62f,.43f,.23f,1});
    }
    /** Armed low-poly opponent with helmet, armor, animated legs and rifle. */
    private void drawEnemy(Enemy e){
        float bob=(float)Math.sin(gameTime*5.5f+e.x)*.035f;
        float stride=(float)Math.sin(gameTime*7.0f+e.z)*.20f;
        drawBox(e.x,.98f+bob,e.z,.68f,1.72f,.55f,new float[]{.20f,.25f,.22f,1});
        drawBox(e.x,1.12f+bob,e.z,.76f,.72f,.59f,new float[]{.29f,.32f,.25f,1});
        drawBox(e.x,1.18f+bob,e.z-.32f,.48f,.48f,.045f,new float[]{.13f,.16f,.14f,1});
        drawBox(e.x,2.0f+bob,e.z,.48f,.48f,.47f,new float[]{.57f,.40f,.29f,1});
        drawBox(e.x,2.19f+bob,e.z,.53f,.22f,.53f,new float[]{.15f,.19f,.17f,1});
        drawBox(e.x-.43f,1.22f+bob,e.z,.20f,.78f,.24f,new float[]{.22f,.27f,.22f,1});
        drawBox(e.x+.43f,1.22f+bob,e.z,.20f,.78f,.24f,new float[]{.22f,.27f,.22f,1});
        drawBox(e.x-.22f,.38f+stride*.35f,e.z,.24f,.72f,.27f,new float[]{.12f,.15f,.14f,1});
        drawBox(e.x+.22f,.38f-stride*.35f,e.z,.24f,.72f,.27f,new float[]{.12f,.15f,.14f,1});
        drawEnemyRifle(e,bob);
    }
    private void drawEnemyRifle(Enemy e,float bob){
        float a=e.yaw,cs=(float)Math.cos(a),sn=(float)Math.sin(a);
        float cx=e.x+sn*.43f,cy=1.28f+bob,cz=e.z-cs*.43f;
        enemyPart(cx,cy,cz,0,0,0,.15f,.14f,.58f,a,new float[]{.075f,.085f,.08f,1});
        enemyPart(cx,cy,cz,0,0,.30f,.13f,.12f,.25f,a,new float[]{.25f,.20f,.13f,1});
        enemyPart(cx,cy,cz,0,0,-.47f,.055f,.06f,.48f,a,METAL);
        enemyPart(cx,cy,cz,0,-.18f,.03f,.12f,.28f,.16f,a,new float[]{.09f,.10f,.09f,1});
        enemyPart(cx,cy,cz,0,.12f,-.02f,.11f,.07f,.20f,a,METAL);
        if(e.muzzle && System.nanoTime()-e.attack<100_000_000L)
            enemyPart(cx,cy,cz,0,0,-.76f,.16f,.16f,.20f,a,new float[]{1f,.58f,.08f,1});
    }
    private void enemyPart(float bx,float by,float bz,float lx,float ly,float lz,float sx,float sy,float sz,float angle,float[] color){
        float x=bx+(float)Math.sin(angle)*lz+(float)Math.cos(angle)*lx;
        float z=bz-(float)Math.cos(angle)*lz+(float)Math.sin(angle)*lx;
        Matrix.setIdentityM(model,0);Matrix.translateM(model,0,x,by+ly,z);
        Matrix.rotateM(model,0,(float)Math.toDegrees(angle),0,1,0);Matrix.scaleM(model,0,sx,sy,sz);
        Matrix.multiplyMM(mvp,0,view,0,model,0);Matrix.multiplyMM(out,0,proj,0,mvp,0);
        GLES20.glUseProgram(program);GLES20.glUniformMatrix4fv(mvpHandle,1,false,out,0);GLES20.glUniformMatrix4fv(modelHandle,1,false,model,0);GLES20.glUniform4fv(colorHandle,1,color,0);
        GLES20.glUniform3f(cameraHandle,px,1.68f,pz);GLES20.glUniform1f(timeHandle,gameTime);GLES20.glUniform1f(materialHandle,3f);
        GLES20.glEnableVertexAttribArray(posHandle);cube.position(0);GLES20.glVertexAttribPointer(posHandle,3,GLES20.GL_FLOAT,false,0,cube);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,36);GLES20.glDisableVertexAttribArray(posHandle);
    }
    /** First-person rifle assembly: stock, receiver, barrel, handguard, magazine, grip and optic. */
    private void drawRifle(float fx,float fy,float fz){
        float rx=(float)Math.cos(yaw),rz=(float)Math.sin(yaw);
        float bob=(float)Math.sin(walkPhase)*.018f*(Math.abs(moveX)+Math.abs(moveY));
        float bx=px+fx*.78f+rx*.34f+reloadAnim*.10f,by=1.12f-pitch*.08f+bob-recoil*.25f-reloadAnim*.30f,bz=pz+fz*.78f+rz*.34f+recoil*.35f;
        drawWeaponPart(bx,by,bz,0,0,0,.25f,.23f,.72f,new float[]{.12f,.14f,.15f,1});
        drawWeaponPart(bx,by,bz,0,0,.47f,.20f,.19f,.42f,new float[]{.29f,.22f,.15f,1}); // stock
        drawWeaponPart(bx,by,bz,0,0,-.52f,.105f,.105f,.58f,METAL); // barrel
        drawWeaponPart(bx,by,bz,0,-.17f,-.02f,.16f,.32f,.22f,new float[]{.09f,.10f,.11f,1}); // grip
        drawWeaponPart(bx,by,bz,0,.17f,.03f,.16f,.09f,.24f,new float[]{.08f,.09f,.10f,1}); // rail
        drawWeaponPart(bx,by,bz,0,.23f,.03f,.11f,.11f,.14f,new float[]{.05f,.06f,.06f,1}); // optic
        drawWeaponPart(bx,by,bz,0,.03f,-.31f,.14f,.05f,.16f,new float[]{.28f,.30f,.29f,1}); // front sight
        if(firing&&ammo>0&&System.nanoTime()-lastShot<65_000_000L)
            drawWeaponPart(bx,by,bz,0,0,-.91f,.18f,.18f,.22f,new float[]{1,.62f,.12f,1});
    }
    private void drawWeaponPart(float bx,float by,float bz,float lx,float ly,float lz,float sx,float sy,float sz,float[] color){
        float rx=(float)Math.cos(yaw),rz=(float)Math.sin(yaw);
        float x=bx+rx*lx+(float)Math.sin(yaw)*lz;
        float z=bz+rz*lx+(float)Math.cos(yaw)*lz;
        Matrix.setIdentityM(model,0);Matrix.translateM(model,0,x,by+ly,z);
        Matrix.rotateM(model,0,(float)Math.toDegrees(yaw),0,1,0);Matrix.scaleM(model,0,sx,sy,sz);
        Matrix.multiplyMM(mvp,0,view,0,model,0);Matrix.multiplyMM(out,0,proj,0,mvp,0);
        GLES20.glUseProgram(program);GLES20.glUniformMatrix4fv(mvpHandle,1,false,out,0);GLES20.glUniformMatrix4fv(modelHandle,1,false,model,0);GLES20.glUniform4fv(colorHandle,1,color,0);
        GLES20.glUniform3f(cameraHandle,px,1.68f,pz);GLES20.glUniform1f(timeHandle,gameTime);
        float mat=(color[0]<.23f)?3f:((color[0]>.7f&&color[1]>.5f)?0f:((color[0]>.3f&&color[1]<.3f)?2f:1f));GLES20.glUniform1f(materialHandle,mat);
        GLES20.glEnableVertexAttribArray(posHandle);cube.position(0);GLES20.glVertexAttribPointer(posHandle,3,GLES20.GL_FLOAT,false,0,cube);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,36);GLES20.glDisableVertexAttribArray(posHandle);
    }

    private void update(float dt,long now){
        float speed=4.4f,forward=-moveY,side=moveX;
        if(Math.abs(moveX)+Math.abs(moveY)>.08f)walkPhase+=dt*10.5f;
        float nx=px+(float)(Math.cos(yaw)*side+Math.sin(yaw)*forward)*speed*dt;
        float nz=pz+(float)(Math.sin(yaw)*side-Math.cos(yaw)*forward)*speed*dt;
        px=Math.max(-16,Math.min(16,nx));pz=Math.max(-36,Math.min(15,nz));
        if(firing&&now-lastShot>145_000_000L){lastShot=now;if(ammo>0){ammo--;recoil=.22f;shoot();}}
        for(Enemy e:enemies)if(e.hp>0){
            float dx=px-e.x,dz=pz-e.z,d=(float)Math.sqrt(dx*dx+dz*dz);
            e.yaw=(float)Math.atan2(dx,-dz);e.muzzle=false;
            if(d>7.5f){e.x+=dx/Math.max(1f,d)*dt*.72f;e.z+=dz/Math.max(1f,d)*dt*.72f;}
            if(d<19f&&d>1.8f&&now-e.attack>820_000_000L){
                e.attack=now;e.muzzle=true;
                if(random.nextFloat()<(d<9f?.78f:.48f))health=Math.max(0,health-(d<9f?7:4));
            }
        }
        if(bombPlanted){long left=35-(now-bombStart)/1_000_000_000L;bombSeconds=Math.max(0,left);if(left<=0)roundWon=true;}
        if(health<=0)dead=true;
        int alive=0;for(Enemy e:enemies)if(e.hp>0)alive++;
        if(alive==0&&!bombPlanted&&!roundWon){spawn();reserve=Math.min(180,reserve+30);}
    }
    private void shoot(){
        float fx=-(float)Math.sin(yaw),fz=-(float)Math.cos(yaw);
        Enemy best=null;float bestD=100;
        for(Enemy e:enemies)if(e.hp>0){float dx=e.x-px,dz=e.z-pz,d=(float)Math.sqrt(dx*dx+dz*dz);float dot=(dx*fx+dz*fz)/Math.max(.001f,d);float cross=Math.abs(dx*fz-dz*fx)/Math.max(.001f,d);if(dot>.1f&&cross<.8f&&d<bestD){best=e;bestD=d;}}
        if(best!=null){best.hp-=50;if(best.hp<=0)kills++;}
    }
    private void drawBox(float x,float y,float z,float sx,float sy,float sz,float[] color){
        Matrix.setIdentityM(model,0);Matrix.translateM(model,0,x,y,z);Matrix.scaleM(model,0,sx,sy,sz);
        Matrix.multiplyMM(mvp,0,view,0,model,0);Matrix.multiplyMM(out,0,proj,0,mvp,0);
        GLES20.glUseProgram(program);GLES20.glUniformMatrix4fv(mvpHandle,1,false,out,0);GLES20.glUniformMatrix4fv(modelHandle,1,false,model,0);GLES20.glUniform4fv(colorHandle,1,color,0);
        GLES20.glUniform3f(cameraHandle,px,1.68f,pz);GLES20.glUniform1f(timeHandle,gameTime);
        float mat=(color[0]<.23f)?3f:((color[0]>.7f&&color[1]>.5f)?0f:((color[0]>.3f&&color[1]<.3f)?2f:1f));GLES20.glUniform1f(materialHandle,mat);
        GLES20.glEnableVertexAttribArray(posHandle);cube.position(0);GLES20.glVertexAttribPointer(posHandle,3,GLES20.GL_FLOAT,false,0,cube);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,36);GLES20.glDisableVertexAttribArray(posHandle);
    }
}
