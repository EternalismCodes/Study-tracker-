import numpy as np,os
from PIL import Image
from multiprocessing import Pool
S=440;L=np.array([-.5,.75,.45]);L/=np.linalg.norm(L)
n=np.linalg.norm
def sph(p,c,r):return n(p-c,axis=-1)-r
def box(p,c,b,r=.04):
    q=np.abs(p-c)-np.array(b)+r;return n(np.maximum(q,0),axis=-1)+np.minimum(q.max(-1),0)-r
def cyl(p,c,r,h):
    q=p-c;d=np.stack([n(q[...,[0,2]],axis=-1)-r,np.abs(q[...,1])-h],-1)
    return np.minimum(d.max(-1),0)+n(np.maximum(d,0),axis=-1)
def scene(p,st):
    x,y,z=p[...,0],p[...,1],p[...,2];rad=n(p[...,[0,2]],axis=-1);a=np.arctan2(z,x)
    w=1+(.07*np.sin(5*a)+.04*np.sin(11*a+y*7))*np.clip(rad,0,1)**2
    out=[(np.maximum(rad-np.clip(1.15+y*.85,0,1.15)*w,np.maximum(y,-1.25-y))*.6,(.68,.45,.38)),
         (cyl(p,(0,.03,0),1.12,.07)-.07+(1-w)*.5,(.36,.74,.42))]
    add=lambda d,c:out.append((d,c))
    for k,h in enumerate((.12,.21,.29)):add(box(p,(.55,h,.42),(.22-.02*k,.045,.15)),[(.9,.33,.36),(.98,.75,.25),(.3,.55,.9)][k])
    if st==0:
        add(cyl(p,(-.1,.32,0),.035,.2),(.3,.6,.3))
        for s in(-1,1):add(sph(p,(-.1+s*.14,.55,0),.13),(.5,.85,.35))
    else:
        h=[0,.55,.75,.95][st];tx,tz=-.45,-.2
        add(cyl(p,(tx,h/2,tz),.08,h/2),(.5,.3,.2))
        for dx,dy,r in((0,.12,.3),(-.22,-.02,.2),(.2,0,.22),(.03,.34,.2)):
            k=.7+st*.15;add(sph(p,(tx+dx*k,h+dy*k,tz+dz if False else tz),r*k),(.98,.55,.68) if st==3 else (.22,.62,.45))
    if st>=2:
        add(box(p,(.3,.34,-.35),(.25,.22,.22)),(.97,.91,.8))
        q=p-(.3,.55,-.35);add(np.maximum((np.abs(q[...,0])+q[...,1]-.34)*.7,np.maximum(np.abs(q[...,2])-.27,-q[...,1])),(.88,.36,.3))
        add(box(p,(.3,.27,-.12),(.07,.13,.02),.01),(1,.8,.3))
    if st==3:
        add(cyl(p,(.72,.55,-.05),.025,.5),(.85,.85,.9))
        add(box(p,(.88,.92,-.05),(.16,.1,.015),.01),(.55,.4,.95))
        add((np.abs(p-(0,1.62,0)).sum(-1)-.2)*.57,(1,.83,.25))
    d=np.stack([o[0] for o in out]);i=d.argmin(0)
    return d.min(0),np.array([o[1] for o in out])[i]
def render(job):
    st,f=job;t=f/12*2*np.pi;S2=S
    u,v=np.meshgrid(np.linspace(-1.55,1.55,S2),np.linspace(1.55,-1.55,S2))
    el=.45;fw=-np.array([0,np.sin(el),np.cos(el)]);up=np.array([0,np.cos(el),-np.sin(el)])
    ro=(u[...,None]*(1,0,0)+v[...,None]*up+(0,.2,0)-fw*5).reshape(-1,3)
    R=np.array([[np.cos(t),0,np.sin(t)],[0,1,0],[-np.sin(t),0,np.cos(t)]])
    ro=ro@R.T;rd=R@fw;light=R@L
    dist=np.full(len(ro),2.5);hit=np.zeros(len(ro),bool);idx=np.arange(len(ro))
    for _ in range(110):
        d,_c=scene(ro[idx]+rd*dist[idx,None],st);dist[idx]+=d*.85
        hit[idx[d<.004]]=True;idx=idx[(d>=.004)&(dist[idx]<8)]
        if not len(idx):break
    img=np.zeros((len(ro),4));h=np.where(hit)[0];p=ro[h]+rd*dist[h,None];_,col=scene(p,st)
    e=np.eye(3)*.003
    N=np.stack([scene(p+e[k],st)[0]-scene(p-e[k],st)[0] for k in range(3)],-1);N/=n(N,axis=-1)[:,None]+1e-9
    sh=np.ones(len(p));s=np.full(len(p),.03)
    for _ in range(28):
        d,_c=scene(p+light*s[:,None],st);sh=np.minimum(sh,np.clip(8*d/s,0,1));s+=np.clip(d,.03,.2)
    ao=np.clip(sum(scene(p+N*k,st)[0]/k for k in(.05,.12,.25))/3,0,1)*.7+.3
    dif=np.clip(N@light,0,1)*sh
    amb=(.5+.5*N[:,1])[:,None]*np.array([.42,.45,.68])+.12
    rim=(np.clip(1+N@rd,0,1)**3)[:,None]*np.array([.45,.3,.7])
    c=col*(amb*ao[:,None]+dif[:,None]*np.array([1.05,.9,.7]))+rim*.6
    img[h,:3]=np.clip(c,0,1)**.95;img[h,3]=1
    Image.fromarray((img.reshape(S,S,4)*255).astype(np.uint8),'RGBA').resize((400,400),Image.LANCZOS).save(f'app/src/main/res/drawable-nodpi/isle{st}_{f}.png',optimize=True)
os.makedirs('app/src/main/res/drawable-nodpi',exist_ok=True)
Pool().map(render,[(s,f) for s in range(4) for f in range(12)])
a=Image.new('RGBA',(1600,400),(30,27,60,255))
for s in range(4):a.alpha_composite(Image.open(f'app/src/main/res/drawable-nodpi/isle{s}_0.png'),(s*400,0))
a.resize((1000,250)).save('/home/claude/sheet.png')
