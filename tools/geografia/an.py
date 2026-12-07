import json,collections
def rings(g):
    polys = g['coordinates'] if g['type']=='MultiPolygon' else [g['coordinates']]
    return [p[0] for p in polys]
def pip(lon,lat,r):
    c=False
    for i in range(len(r)):
        xi,yi=r[i][:2]; xj,yj=r[i-1][:2]
        if (yi>lat)!=(yj>lat) and lon<(xj-xi)*(lat-yi)/(yj-yi)+xi: c=not c
    return c
land=[]
for f in ('nom_Provincia_de_Lima__Peru_.json','nom_Provincia_Constitucional_del_Callao__Peru_.json'):
    d=json.load(open(f,encoding='utf-8'))
    land+=rings(d[0]['geojson'])
def en_tierra(lon,lat): return any(pip(lon,lat,r) for r in land)
S={}; C=[]
for l in open('geo_data.tsv',encoding='utf-8'):
    p=l.rstrip('\n').split('\t')
    if p[0]=='S' and p[1]!='id':
        g=json.loads(p[4]); r=g['coordinates'][0]
        xs=[q[0] for q in r]; ys=[q[1] for q in r]
        S[int(p[1])]=dict(est=int(p[3]),x0=min(xs),x1=max(xs),y0=min(ys),y1=max(ys))
    elif p[0]=='C': C.append((int(p[1]),int(p[2]),float(p[3]),float(p[4])))
print('sectores',len(S),'estaciones',len({s['est'] for s in S.values()}))
# sectores por comisaria
ps=collections.Counter(s['est'] for s in S.values()); print('sectores por comisaria:',dict(collections.Counter(ps.values())))
# clasificacion de sectores
def clasif(s):
    pts=[(s['x0']+(s['x1']-s['x0'])*i/4, s['y0']+(s['y1']-s['y0'])*j/4) for i in range(5) for j in range(5)]
    t=sum(en_tierra(x,y) for x,y in pts)
    return 'tierra' if t==25 else 'mar' if t==0 else 'parcial'
cl={k:clasif(v) for k,v in S.items()}
print('sectores:',collections.Counter(cl.values()))
fuera=0; mar=0; mar_ids=collections.Counter()
for cid,sid,lat,lon in C:
    s=S[sid]
    if not (s['x0']<=lon<=s['x1'] and s['y0']<=lat<=s['y1']): fuera+=1
    if not en_tierra(lon,lat): mar+=1; mar_ids[sid]+=1
n=len(C)
print('muestra de denuncias',n,'| fuera de su sector',fuera,'| fuera de tierra firme',mar,'(%.1f%%)'%(100*mar/n),'| extrapolado a 31705:',round(mar/n*31705))
# por comisaria
est=collections.defaultdict(lambda:[0,0,0,0])
for sid,s in S.items(): est[s['est']][0]+=1; est[s['est']][1]+= (cl[sid]!='tierra')
for cid,sid,lat,lon in C:
    e=est[S[sid]['est']]; e[2]+=1; e[3]+= (not en_tierra(lon,lat))
conmar=[k for k,v in est.items() if v[3]>0]
print('comisarias con denuncias en el agua:',len(conmar),'de',len(est),'| comisarias con TODOS sus sectores en tierra:',sum(1 for v in est.values() if v[1]==0))
for k in (1,2,3,4): v=est[k]; print('comisaria',k,'sectores',v[0],'no totalmente en tierra',v[1],'denuncias muestra',v[2],'en agua',v[3])
# 88 en el oceano?
ocean=[k for k,v in mar_ids.items()]
print('sectores con denuncias en el agua:',len(ocean),'| los 5 con mas:',mar_ids.most_common(5))
import statistics
print('denuncias por sector (muestra) min/med/max',min(collections.Counter(c[1] for c in C).values()),statistics.median(collections.Counter(c[1] for c in C).values()),max(collections.Counter(c[1] for c in C).values()))
print('comisarias sin ningun sector en tierra:',sum(1 for v in est.values() if v[0]==v[1]))
json.dump({'cl':cl},open('cl.json','w'))
