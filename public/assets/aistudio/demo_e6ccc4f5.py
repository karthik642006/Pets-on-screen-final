"""Reference locale router; never executes commands."""
import json,pathlib,random,sys,unicodedata
from runtime import PetBrain
ROOT=pathlib.Path(__file__).parent
ASSET=ROOT/'android/app/src/main/assets/petbrain'
def norm(s):
    return ' '.join(''.join(c if unicodedata.category(c)[0] in 'LMN' else ' ' for c in unicodedata.normalize('NFC',s[:500]).lower()).split())
model=PetBrain(ASSET/'model.json')
cfg=json.loads((ASSET/'companion.json').read_text())
aliases={norm(k):v for k,v in cfg['exact_action_aliases'].items()}
canonical={norm(k):v for k,v in cfg['global_canonical_aliases'].items()}
def respond(text,language='en',pet_name='Sheru Bhai',user_name=None):
    n=norm(text)
    explicit=canonical.get(n) or aliases.get(n) or aliases.get(n.removesuffix(' please'))
    pred=model.predict(text)
    intent=explicit or pred['intent']
    result={'intent':intent,'action':None,'requiresConfirmation':False}
    localized=cfg['localized_replies'].get(language,{})
    if intent in cfg['actions']:
        result.update(action=cfg['actions'][intent],requiresConfirmation=explicit is None)
        command=cfg['localized_commands'].get(language,{}).get(intent) or (result['action']['id'] or result['action']['type']).replace('_',' ').lower()
        result['reply']=localized.get('CONFIRM','Did you mean {command}?').replace('{command}',command) if explicit is None else localized.get('OK','Okay.')
    elif intent=='RECALL_NAME' and not user_name:
        result['reply']=localized.get('NO_NAME','I do not know your name yet.')
    else:
        result['reply']=localized.get(intent) or random.choice(cfg['responses'].get(intent,cfg['responses']['UNKNOWN']))
        result['reply']=result['reply'].replace('{pet}',pet_name).replace('{user}',user_name or '')
    return result
if __name__=='__main__':
    lang=sys.argv[1] if len(sys.argv)>1 else 'en'
    for s in sys.argv[2:]: print(json.dumps({'input':s,**respond(s,lang)},ensure_ascii=False))
