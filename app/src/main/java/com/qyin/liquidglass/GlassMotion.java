/* Copyright (c) 2026 Qyin24 | SPDX-License-Identifier: MIT */
package com.qyin.liquidglass;

import static java.lang.Math.*;

/** Dimensionless springs. Give each component its own instance and retain it through a re-grab. */
public final class GlassMotion {
    public static double clamp(double x,double a,double b){return min(b,max(a,x));}
    public static final class Spring {
        public double x,v,t,k,z;
        public Spring(double k,double z){tune(k,z);}
        public void tune(double k,double z){this.k=k;this.z=z;}
        public void reset(double value){x=t=value;v=0;}
        void step(double dt){v+=dt*((t-x)*k*k-2*k*z*v);x+=v*dt;}
        boolean settle(){
            if(abs(x-t)+abs(v)*.02>=.00065)return true;
            reset(t);return false;
        }
    }
    public final Spring press=new Spring(28,.78), x=new Spring(37,.78), y=new Spring(37,.78),
        wave=new Spring(32,.325), position=new Spring(39,.86), speed=new Spring(41,.9),
        size=new Spring(39,.86);
    private final Spring[] springs={press,x,y,wave,position,speed,size};
    private boolean tap, held, settling;
    private long last;
    public float dx,dy,sx=1,sy=1,glyph=1,pressure,pulse;
    public static final int BUTTON=0, TABS=1, SLIDER=2, SWITCH=3;
    public final int kind;
    public GlassMotion(int kind){this.kind=kind;}
    public boolean held(){return held;}
    public void begin(boolean reduced){
        tap=settling=false;held=true;
        press.tune(28,.78);press.t=1;
        if(kind==BUTTON&&!reduced)wave.v=clamp(wave.v+46,23,48);
        position.tune(kind==SLIDER?55:39,kind==SLIDER?.92:.86);size.tune(39,.86);
    }
    public void drag(double rx,double ry,GlassStyle style){
        boolean reduced=style.reduced();
        x.tune(37*clamp(style.follow,.35,2),.78);y.tune(x.k,.78);
        x.t=reduced?0:.19*tanh(rx*2.4);y.t=reduced?0:.19*tanh(ry*2.4);
    }
    public void end(boolean clicked,boolean cancel,GlassStyle style){
        held=false;
        double release=clamp(style.release,.35,2);
        tap=kind==BUTTON&&clicked&&!cancel&&!style.reduced();
        x.t=y.t=0;
        if(kind==TABS){
            settling=true;
            double cap=.55+6.8*abs(position.t-position.x);
            position.v=cap*tanh(position.v/cap);
            position.tune((cancel?23:17.8)/release,.85);size.tune(position.k,.85);
        }else if(kind==SWITCH){
            settling=true;position.tune(27/release,.82);
        }else if(!tap){press.tune(28/release,.78);press.t=0;}
    }
    public void idle(){last=0;}
    public boolean frame(long nanoTime,GlassStyle style){
        double dt=last==0?.01:(nanoTime-last)*1e-9;
        last=nanoTime;
        boolean more=tick(dt,style);
        if(!more)idle();
        return more;
    }
    public boolean tick(double seconds,GlassStyle s){
        boolean reduced=s.reduced();
        double dt=clamp(seconds,0,.04), release=clamp(s.release,.35,2);
        int n=max(1,(int)ceil(dt*240));
        if(reduced){
            tap=settling=false;press.t=held?1:0;x.t=y.t=wave.t=speed.t=0;
            for(Spring a:springs)a.reset(a.t);
        }else for(int i=0;i<n;i++){
            if(tap&&press.x>=.71){
                tap=false;press.t=0;press.tune(20/release,.59);wave.v=max(-41,wave.v-19);
            }
            if(settling&&abs(position.x-position.t)<.105&&abs(position.v)<2.8){
                settling=false;press.tune(18.5/release,.72);press.t=0;
            }
            speed.t=min(1,abs(position.v)/8);
            for(Spring a:springs)a.step(dt/n);
        }
        boolean moving=tap||settling;
        for(Spring a:springs)moving|=a.settle();
        pressure=(float)clamp(press.x,0,1);
        double a=reduced?0:press.x,b=clamp(s.stretch,0,2);
        dx=(float)x.x;dy=(float)y.x;
        pulse=(float)(clamp(wave.x,-.95,.99)*(1-clamp(hypot(x.x,y.x)*8,0,1)));
        double impulse=(s.play?.063:.078)*pulse*clamp(s.elasticity,0,2);
        sx=(float)(1+.105*a+b*(.44*abs(dx)-.16*abs(dy))+impulse);
        sy=(float)(1+.105*a+b*(.44*abs(dy)-.16*abs(dx))-impulse);
        glyph=(float)(1+.058*a-.013*pulse);
        if(kind==TABS){
            sx=(float)(1+a*(.15+.28*speed.x*b));sy=(float)(1+a*(.29-.24*speed.x*b));
        }else if(kind==SLIDER||kind==SWITCH){
            double v=min(1,abs(position.v)/8);
            sx=(float)(1+a*((kind==SLIDER?.29:.18)+v*b*.25));
            sy=(float)(1+a*((kind==SLIDER?.29:.15)-v*b*.12));
        }
        return moving;
    }
}
