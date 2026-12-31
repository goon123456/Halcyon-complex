"""People, as something to build with: put against whatever is already there, sunk into it as deep as wanted, and sewn on. ward.py and litter.py use it."""
import numpy as np
from field import Field, fbm
from cast import person
from frost import armout
A = lambda *p: np.array(p, float)
unit = lambda v: np.asarray(v, float)/max(np.linalg.norm(v), 1e-9)
def onto(base, p, off=0., n=8):
    """The nearest place that lies this far outside of base."""
    p = A(*p)
    for _ in range(n): p = p+base.normal(p[None], .04)[0]*np.clip(off-base.at(p[None])[0], -.12, .12)
    return p
def frame(u, n): u = unit(u); n = unit(A(*n)-u*(A(*n)@u)); return np.stack([np.cross(u, n), u, n], 1)       # x, up, out
def lie(L, base, p, u, rng, k=1., sink=.03, K=None, open=30, face=None, arms=(1,1), legs=(1,1), look=.55):
    """Somebody lying against base with their chest at p and their head towards u. L: skin, raw, bone, eye."""
    skin, raw, bone, eye = L; p = onto(base, p, .04*k-sink); n = base.normal(p[None], .08)[0]; F = frame(u, n); x, u, n = F.T; at = lambda a, b, c: p+(x*a+u*b+n*c)*k; on = lambda q, off: onto(base, q, off*k-sink*.6)
    pel = on(at(0,-.42,0), .05); mid = on(at(0,-.21,0), .035); skin.chain([at(0,.10,0),at(0,0,.01),mid,pel], [.105*k,.125*k,.088*k,.110*k], .05); skin.chain([at(-.15,.12,0),at(.15,.12,0)], [.062*k]*2, .05)
    for i in range(5):
        for s in (1,-1): skin.chain([at(s*.125*np.sin(a),.075-.045*i-.02*a,.010+.118*np.cos(a)) for a in np.linspace(.25,1.55,6)], [.0115*k]*6, .014)
    for s in (1,-1):
        skin.chain([at(.02*s,.150,.085),at(.10*s,.165,.070),at(.165*s,.150,.030)], [.013*k]*3, .014)
        if arms[0 if s > 0 else 1]:
            a = at(.165*s,.115,.0); e = on(a+(x*s*rng.uniform(.5,1)+u*rng.uniform(-1,.6))*.27*k, .035); w = on(e+(x*s*rng.uniform(-.8,.6)+u*rng.uniform(-1,1))*.25*k, .03); skin.chain([a,(a+e)/2,e], [.054*k,.046*k,.034*k], .025); skin.chain([e,e+(w-e)*.35,w], [.035*k,.037*k,.021*k], .015); skin.ell(e, (.036*k,)*3, .012); hand(skin, bone, base, w, w-e, k, rng, sink)
        if legs[0 if s > 0 else 1]:
            a = pel+x*.075*s*k; e = on(a+(-u*rng.uniform(.3,1)+x*s*rng.uniform(.1,.9))*.42*k, .05); w = on(e+(-u*rng.uniform(.5,1)-x*s*rng.uniform(-.3,.6))*.40*k, .03); skin.chain([a,(a+e)/2,e], [.080*k,.066*k,.046*k], .03); skin.ell(e, (.050*k,)*3, .015); skin.chain([e,e+(w-e)*.35,w], [.046*k,.050*k,.028*k], .02); f = on(w+(unit(w-e)*.4+x*s)*.14*k, .02); skin.chain([w,(w+f)/2,f], [.033*k,.030*k,.022*k], .02)
    c = at(0,.20,.02); h = p+(u*.36+n*.085)*k; t = unit(n*look+x*rng.uniform(-.4,.4)+u*.1); H = frame(unit(u+x*rng.uniform(-.35,.35)), t); skin.chain([c,(c+h)/2,h-t*.03*k], [.056*k,.050*k,.052*k], .03); person(skin, raw, bone, eye, h, H, (K or 1.05)*k, open, (1,1), rng.uniform(-8,8)); return h, H
def hand(skin, bone, base, w, way, k, rng, sink=.03):
    u = unit(way); n = base.normal(w[None], .05)[0]; s = unit(np.cross(u, n)); u = unit(np.cross(n, s)); c = w+u*.055*k; skin.chain([w,c-s*.018*k,c+s*.018*k], [.022*k,.024*k,.023*k], .015)
    for o, a, l in ((-.034,-.25,.075),(-.012,-.08,.090),(.010,.06,.086),(.031,.24,.066)): d = unit(u*np.cos(a)+s*np.sin(a)); b = c+(u*.022+s*o)*k; q = [b, onto(base, b+d*l*.5*k, .022*k-sink*.3, 4), onto(base, b+d*l*k, .006*k-sink*.3, 4)]; skin.chain(q, [.0115*k,.0105*k,.0085*k], .006)
    d = unit(u*.5-s); skin.chain([c-s*.02*k,c-s*.02*k+d*.045*k,c-s*.02*k+d*.075*k], [.014*k,.012*k,.010*k], .008)
def sew(skin, raw, thread, base, pts, rng, k=1., gap=.055, wide=.045, w=.018):
    """A seam through these points, and the thread that keeps it shut."""
    P = [onto(base, q, .0) for q in pts]; P = [onto(skin, P[i]*(1-t)+P[i+1]*t, .0, 5) for i in range(len(P)-1) for t in np.arange(0, 1, .25)]+[onto(skin, P[-1], 0., 5)]
    skin.chain(P, [w*k]*len(P), .02, True); raw.chain([q-skin.normal(q[None],.03)[0]*.012*k for q in P], [w*.9*k]*len(P), .01)
    L = np.r_[0, np.cumsum([np.linalg.norm(P[i+1]-P[i]) for i in range(len(P)-1)])]
    for d in np.arange(gap*.5, L[-1], gap*k): i = min(np.searchsorted(L, d), len(P)-1); q = P[i]; v = unit(P[i]-P[i-1]) if i else unit(P[1]-P[0]); n = skin.normal(q[None], .04)[0]; s = unit(np.cross(v, n)+v*rng.uniform(-.4,.4)); ww = wide*k*rng.uniform(.8,1.3); thread.chain([onto(skin, q-s*ww, -.004, 3),onto(skin, q-s*ww*.8, .010, 3),q+n*.020*k,onto(skin, q+s*ww*.8, .010, 3),onto(skin, q+s*ww, -.004, 3)], [.0085*k]*5, .004)
def arm(skin, bone, p, e, w, k, rng): skin.chain([p,(p+e)/2,e], [.056*k,.047*k,.035*k], .03); skin.ell(e, (.037*k,)*3, .012); skin.chain([e,e+(w-e)*.35,w], [.035*k,.038*k,.022*k], .018)
