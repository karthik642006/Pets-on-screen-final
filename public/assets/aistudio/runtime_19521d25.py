import json, unicodedata, math, pathlib
import numpy as np
def features(s):
    s=unicodedata.normalize('NFC',s).lower()
    words=''.join(c if unicodedata.category(c)[0] in 'LMN' else ' ' for c in s).split()
    f=set()
    for w in words:
        f.add('w:'+w)
        t='^'+w+'$'
        for n in (2,3,4):
            for i in range(len(t)-n+1): f.add('c:'+t[i:i+n])
    for a,b in zip(words,words[1:]): f.add('b:'+a+' '+b)
    return f
class PetBrain:
    def __init__(self,path):
        self.model=json.loads(pathlib.Path(path).read_text())
        d=self.model
        self.index={k:i for i,k in enumerate(d['features'])}
        self.weights=np.array(d['weights'],dtype=float)/d['scale']
        self.bias=np.array(d['bias'],dtype=float)/d['scale']
    def predict(self,text):
        d=self.model
        f=features(text[:500])
        ids=sorted(self.index[x] for x in f if x in self.index)
        coverage=len(ids)/max(1,len(f))
        s=self.bias.copy()
        if ids: s+=self.weights[:,ids].sum(axis=1)/math.sqrt(len(ids))
        p=np.exp(s-max(s)); p/=p.sum()
        best,second=np.argsort(-p)[:2]
        raw=d['labels'][best]
        accepted=bool(ids and coverage>=d['min_coverage'] and p[best]>=d['min_probability'] and p[best]-p[second]>=d['min_margin'])
        return {'intent':raw if accepted else 'UNKNOWN','candidate':raw,'confidence':round(float(p[best]),4),'margin':round(float(p[best]-p[second]),4),'coverage':round(coverage,4)}
if __name__=='__main__':
    import sys
    m=PetBrain(pathlib.Path(__file__).parent/'android/app/src/main/assets/petbrain/model.json')
    for x in sys.argv[1:]: print(x,m.predict(x))
