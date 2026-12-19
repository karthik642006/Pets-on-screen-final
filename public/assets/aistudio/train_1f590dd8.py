import json, re, unicodedata, math, pathlib, collections
import numpy as np
from sklearn.feature_extraction import DictVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.preprocessing import normalize
ROOT=pathlib.Path(__file__).parent
ASSETS=ROOT/'android/app/src/main/assets/petbrain'
def norm(s):
    s=unicodedata.normalize('NFC',s).lower()
    return ' '.join(''.join(c if unicodedata.category(c)[0] in 'LMN' else ' ' for c in s).split())
def features(s):
    words=norm(s).split()
    f={}
    for w in words:
        f['w:'+w]=1
        w='^'+w+'$'
        for n in (2,3,4):
            for i in range(len(w)-n+1): f['c:'+w[i:i+n]]=1
    for a,b in zip(words,words[1:]): f['b:'+a+' '+b]=1
    return f
train=[]; test=[]
for line in (ROOT/'dataset.tsv').read_text().splitlines():
    if not line or line.startswith('#'): continue
    label,a,b=line.split('|')
    train.extend((x,label) for x in a.split(';'))
    test.extend((x,label) for x in b.split(';'))
# Add polite wrappers only to training phrases, never held-out phrases.
aug=list(train)
for s,l in train:
    if s.isascii():
        aug.extend([(s+' please',l),('sheru '+s,l)])
    else: aug.append(('ஷேரு '+s,l))
v=DictVectorizer()
X=normalize(v.fit_transform([features(x) for x,y in aug]))
clf=LogisticRegression(C=30,max_iter=1000,random_state=42)
clf.fit(X,[y for x,y in aug])
scale=1000
data={'format':1,'normalization':'NFC lowercase LMN tokens','labels':clf.classes_.tolist(),'features':v.get_feature_names_out().tolist(),'scale':scale,'weights':np.rint(clf.coef_*scale).astype(int).tolist(),'bias':np.rint(clf.intercept_*scale).astype(int).tolist(),'min_probability':0.20,'min_margin':0.07,'min_coverage':0.30}
ASSETS.mkdir(parents=True,exist_ok=True)
(ASSETS/'model.json').write_text(json.dumps(data,ensure_ascii=False,separators=(',',':')))
from runtime import PetBrain
model=PetBrain(ASSETS/'model.json')
rows=[]
for s,y in test:
    r=model.predict(s)
    rows.append({'text':s,'expected':y,**r,'correct':r['intent']==y})
acc=sum(r['correct'] for r in rows)/len(rows)
report={'training_original':len(train),'training_augmented':len(aug),'holdout_count':len(test),'correct':sum(r['correct'] for r in rows),'accuracy':acc,'model_bytes':(ASSETS/'model.json').stat().st_size,'labels':len(data['labels']),'features':len(data['features']),'test_cases':rows,'caveat':'Handwritten synthetic examples; not a field benchmark. No microphone or Android device testing.'}
(ROOT/'evaluation.json').write_text(json.dumps(report,ensure_ascii=False,indent=2))
print({k:v for k,v in report.items() if k!='test_cases'})
for r in rows:
    if not r['correct']: print(r)
