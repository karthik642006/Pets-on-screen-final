from pathlib import Path
import json
from runtime import features
root=Path(__file__).parent
dst=root/'android/app/src/main/assets/petbrain'
# Action IDs are integration placeholders; host must map to its actual registered behavior IDs.
actions={
'DANCE':('PLAY_ANIMATION','dance'),'JUMP':('PLAY_ANIMATION','jump'),'WALK':('PLAY_ANIMATION','walk'),
'MOVE_LEFT':('MOVE','left'),'MOVE_RIGHT':('MOVE','right'),'HOLD':('HOLD',''),'RESUME':('RESUME',''),
'STOP':('STOP',''),'SLEEP':('PLAY_ANIMATION','sleep'),'WAKE':('PLAY_ANIMATION','wake'),
'EMOTE_HELICOPTER':('PLAY_EMOTE','helicopter'),'EMOTE_CAR':('PLAY_EMOTE','golden_supercar'),
'EMOTE_HORSE':('PLAY_EMOTE','royal_inferno'),'EMOTE_TRANSFORM':('PLAY_EMOTE','transformation'),
'OPEN_EMOTES':('OPEN_PANEL','emotes'),'OPEN_SETTINGS':('OPEN_PANEL','settings'),
'THEME_FIRE':('SET_THEME','fire'),'THEME_ICE':('SET_THEME','ice'),'THEME_FLOWER':('SET_THEME','flower')}
responses={
'GREETING':['Welcome back, boss!','Hey! Ready for an adventure?','வணக்கம்! எப்படி இருக்கீங்க?','Vanakkam boss, sollunga!'],
'HOW_ARE_YOU':['I am ready for another adventure!','Feeling royal today!','நல்லா இருக்கேன்! நீங்க எப்படி?'],
'JOKE':['Why did the lion bring a notebook? To keep track of his pride!','My gold chain is heavy, but my jokes are lighter.','சிங்கம் ஏன் கடிகாரம் போட்டது? நேரத்துக்கு கர்ஜிக்க!'],
'ENCOURAGEMENT':['One step at a time, boss. You can do this.','Keep going. Small progress is still progress.','முயற்சி செய், நிச்சயம் முன்னேறலாம்.'],
'SAD':['I am sorry you are having a hard time. Want to talk?','I can stay here with you for a bit.','உங்களுக்கு கஷ்டமாக இருக்கிறது போல. பேசலாமா?'],
'HAPPY':['That is wonderful! Let us celebrate.','Great news, boss!','அருமை! ரொம்ப சந்தோஷம்.'],
'THANKS':['Anytime, boss!','Happy to help!','பரவாயில்லை!'],
'GOODBYE':['See you later, boss!','I will be here when you return.','பிறகு சந்திப்போம்!'],
'IDENTITY':['I am {pet}, your screen companion.','என் பெயர் {pet}. நான் உங்க செல்ல நண்பன்.'],
'RECALL_NAME':['Your name is {user}.','உங்கள் பெயர் {user}.'],
'CAPABILITIES':['I can move, dance, play emotes, change themes and chat with you.','நான் நடக்கலாம், ஆடலாம், எமோட் காட்டலாம், பேசலாம்.'],
'UNKNOWN':['I did not understand that. Try asking for a dance, emote or theme.','புரியவில்லை. வேறு விதமாக சொல்லுங்க.','Puriyala boss, vera madhiri sollunga.']}
action_replies={
'DANCE':'Ready to dance.','JUMP':'Ready to jump.','WALK':'Ready to walk.','MOVE_LEFT':'I can move left.','MOVE_RIGHT':'I can move right.','HOLD':'I can hold still.','RESUME':'Ready to move again.','STOP':'Stopping.','SLEEP':'Time for a nap.','WAKE':'Ready to wake up.','EMOTE_HELICOPTER':'Ready for the helicopter.','EMOTE_CAR':'Ready for the golden car.','EMOTE_HORSE':'Ready for the royal horse.','EMOTE_TRANSFORM':'Ready to transform.','OPEN_EMOTES':'I can show your emotes.','OPEN_SETTINGS':'I can open pet settings.','THEME_FIRE':'Ready for Royal Fire.','THEME_ICE':'Ready for Frost Flame.','THEME_FLOWER':'Ready for Floral Vine.'}
for k,v in action_replies.items(): responses[k]=[v]
aliases={}
for line in (root/'dataset.tsv').read_text().splitlines():
    if not line or line.startswith('#'): continue
    label,a,_=line.split('|')
    if label in actions:
        for phrase in a.split(';'): aliases[phrase]=label
# Explicit deterministic stop phrases should beat classifier ambiguity.
aliases.update({'stop the emote':'STOP','cancel the animation':'STOP','hold your position':'HOLD','stop speaking':'STOP'})
config={'actions':{k:{'type':v[0],'id':v[1]} for k,v in actions.items()},'exact_action_aliases':aliases,'responses':responses,'profiles':{'sheru':{'name':'Sheru Bhai','style':'royal','pitch':0.83,'rate':0.92},'panther':{'name':'Black Panther','style':'professional','pitch':0.9,'rate':0.95}},'language_note':'Mixed sample responses; select language explicitly in UI. English action acknowledgement defaults; Tamil and Tanglish responses are partial.'}
(dst/'companion.json').write_text(json.dumps(config,ensure_ascii=False,indent=2))
print('Companion asset:',(dst/'companion.json').stat().st_size)
