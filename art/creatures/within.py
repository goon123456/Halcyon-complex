"""People who are already inside something, pushing at its skin: shared by snake.py and glutton.py."""
import numpy as np
from moth_sculpt import rot
A = np.array
def face(f, o, M, k=1.0, tilt=0):
    """o: a point on the skin. M: columns are across, up and out."""
    M = M@rot(0,0,tilt); P = lambda x, y, z: o+M@(A([x,y,z])*k); E = lambda c, r, b, sub=False: f.ell(P(*c), A(r)*k, b*k, sub, M)
    E((0,.02,-.015), (.092,.125,.060), .05); E((0,.075,.012), (.070,.040,.040), .03); [E((q*.050,-.005,.022), (.024,.020,.022), .03) for q in (1,-1)]; E((0,.005,.048), (.013,.036,.022), .018); E((0,-.075,.018), (.038,.026,.030), .03)
    for q in (1,-1): E((q*.034,.030,.062), (.022,.017,.024), .014, True)
    E((0,-.047,.062), (.024,.034,.030), .014, True)                     # a mouth, open
def hand(f, o, M, k=1.0, tilt=0, side=1):
    M = M@rot(0,0,tilt); P = lambda x, y, z: o+M@(A([x*side,y,z])*k); f.ell(P(0,-.01,.004), A((.048,.055,.020))*k, .03*k, rot=M); f.chain([P(0,-.05,.004),P(0,-.15,-.03)], [.032*k,.030*k], .03*k)
    for x, a, L in ((-.036,.32,.085),(-.013,.10,.105),(.012,-.08,.100),(.035,-.26,.078)): c, q = np.sin(-a), np.cos(a); f.chain([P(x,.03,.008),P(x+c*L*.5,.03+q*L*.5,.020),P(x+c*L,.03+q*L,.010)], [.0125*k,.0125*k,.0105*k], .010*k)
    f.chain([P(-.040,-.02,.006),P(-.078,.018,.018),P(-.090,.050,.010)], [.015*k,.0135*k,.011*k], .012*k)
