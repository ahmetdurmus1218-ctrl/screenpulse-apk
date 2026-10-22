# Writes res/drawable/notif_waves_flow*.xml (run: python3 tools/notif_waves.py).
# The home card's wave field (StageBackground in DeviceShowcase.kt) as an animated vector:
# five lines y = base + i*gap + amp*(0.6 sin 2π(1.2u + t + 0.04i) + 0.4 sin 2π(0.5u - 2t)),
# t over 16 s. A path can only morph between two shapes, so each line has K copies: copy k
# morphs keyframe k -> k+1 in its 1/K of the loop and is the only one shown then.
import math, os
K=16; LOOP=16000; N=5; STEP=6
def shape(i,t,W,base,gap,amp):
    pts=[]
    x=0
    while x<=W+0.01:
        u=x/W
        y=base+i*gap+amp*math.sin(2*math.pi*(u*1.2+t+i*0.04))*0.6+amp*math.sin(2*math.pi*(u*0.5-t*2))*0.4
        pts.append((x,y)); x+=STEP
    return 'M'+' L'.join(f'{x:g},{y:.2f}' for x,y in pts)
def make(name,H,amp,gap,sw,peak=0.4):
    W=360; base=H/2-2*gap
    eps=0.0004
    paths=[];targets=[]
    for i in range(N):
        a=0.9-i*0.17
        for k in range(K):
            p0=shape(i,k/K,W,base,gap,amp); p1=shape(i,(k+1)/K,W,base,gap,amp)
            nm=f'w{i}_{k}'
            paths.append(f'''    <path android:name="{nm}" android:pathData="{p0}" android:strokeWidth="{sw}" android:strokeAlpha="{1 if k==0 else 0}">
        <aapt:attr name="android:strokeColor">
            <gradient android:type="linear" android:startX="0" android:startY="0" android:endX="{W}" android:endY="0">
                <item android:color="#005B8CFF" android:offset="0" />
                <item android:color="#{int(0.55*a*255):02X}5B8CFF" android:offset="{peak}" />
                <item android:color="#005B8CFF" android:offset="1" />
            </gradient>
        </aapt:attr>
    </path>''')
            a0=k/K; a1=(k+1)/K
            kf=[(0,0)] if k>0 else [(0,1)]
            if k>0: kf+= [(max(a0-eps,0.0001),0),(a0,1)]
            kf+= [(a1,1)]
            if k<K-1: kf+= [(min(a1+eps,0.9999),0),(1,0)]
            kfs='\n'.join(f'                        <keyframe android:fraction="{f:.5f}" android:value="{v}" />' for f,v in kf)
            interp=f'M0,0 L{a1:.5f},1 L1,1' if k==0 else (f'M0,0 L{a0:.5f},0 L1,1' if k==K-1 else f'M0,0 L{a0:.5f},0 L{a1:.5f},1 L1,1')
            targets.append(f'''    <target android:name="{nm}">
        <aapt:attr name="android:animation">
            <set>
                <objectAnimator android:duration="{LOOP}" android:propertyName="pathData" android:repeatCount="infinite"
                    android:valueFrom="{p0}" android:valueTo="{p1}" android:valueType="pathType">
                    <aapt:attr name="android:interpolator">
                        <pathInterpolator android:pathData="{interp}" />
                    </aapt:attr>
                </objectAnimator>
                <objectAnimator android:duration="{LOOP}" android:repeatCount="infinite">
                    <propertyValuesHolder android:propertyName="strokeAlpha" android:valueType="floatType">
{kfs}
                    </propertyValuesHolder>
                </objectAnimator>
            </set>
        </aapt:attr>
    </target>''')
    nl='\n'
    xml=f'''<?xml version="1.0" encoding="utf-8"?>
<!-- The home card's wave lines (StageBackground in DeviceShowcase.kt: five lines, two sines,
     16 s loop) flowing under the notification's phone. Played smoothly by the system as a
     ProgressBar's indeterminate drawable. A path can only morph between two shapes, so each
     line has {K} copies: copy k morphs keyframe k -> k+1 in its 1/{K} of the loop and is the
     only one shown then. Written by tools/notif_waves.py. -->
<animated-vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt">
    <aapt:attr name="android:drawable">
        <vector android:width="{W}dp" android:height="{H}dp" android:viewportWidth="{W}" android:viewportHeight="{H}">
{nl.join(paths)}
        </vector>
    </aapt:attr>
{nl.join(targets)}
</animated-vector>
'''
    open(os.path.join(os.path.dirname(__file__),'..','app/src/main/res/drawable',name+'.xml'),'w').write(xml)
    print(name,len(xml))
make('notif_waves_flow',64,14,6,1)
make('notif_waves_flow_small',28,6,2.6,0.8)
