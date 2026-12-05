# Writes res/drawable/notif_waves_flow*.xml (run: python3 tools/notif_waves.py).
# The home card's wave field (StageBackground in DeviceShowcase.kt) as an animated vector:
# five lines y = base + i*gap + amp*(0.6 sin 2π(1.2u + t + 0.04i) + 0.4 sin 2π(0.5u - 2t)).
# Each line is one path morphing between its shapes at t = 0 and t = SPAN and back, eased, so
# it undulates like the home card's without any jump: one morph per line is all the system
# has to do each frame.
import math, os
N=5; STEP=6; SPAN=0.2; DURATION=3000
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
    paths=[];targets=[]
    for i in range(N):
        a=0.9-i*0.17
        p0=shape(i,0,W,base,gap,amp); p1=shape(i,SPAN,W,base,gap,amp)
        paths.append(f'''        <path android:name="w{i}" android:pathData="{p0}" android:strokeWidth="{sw}">
            <aapt:attr name="android:strokeColor">
                <gradient android:type="linear" android:startX="0" android:startY="0" android:endX="{W}" android:endY="0">
                    <item android:color="#005B8CFF" android:offset="0" />
                    <item android:color="#{int(0.55*a*255):02X}5B8CFF" android:offset="{peak}" />
                    <item android:color="#005B8CFF" android:offset="1" />
                </gradient>
            </aapt:attr>
        </path>''')
        targets.append(f'''    <target android:name="w{i}">
        <aapt:attr name="android:animation">
            <objectAnimator android:duration="{DURATION}" android:interpolator="@android:interpolator/accelerate_decelerate"
                android:propertyName="pathData" android:repeatCount="infinite" android:repeatMode="reverse"
                android:valueFrom="{p0}" android:valueTo="{p1}" android:valueType="pathType" />
        </aapt:attr>
    </target>''')
    nl='\n'
    xml=f'''<?xml version="1.0" encoding="utf-8"?>
<!-- The home card's wave lines (StageBackground in DeviceShowcase.kt) undulating under the
     notification's phone, played smoothly by the system as a ProgressBar's indeterminate
     drawable. Written by tools/notif_waves.py. -->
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
