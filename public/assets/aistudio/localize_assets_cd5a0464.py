import csv,json,pathlib
root=pathlib.Path(__file__).parent
dst=root/'android/app/src/main/assets/petbrain/companion.json'
cfg=json.loads(dst.read_text())
phrases=list(csv.DictReader((root/'global_phrases.tsv').open(),delimiter='\t'))
replies=list(csv.DictReader((root/'global_replies.tsv').open(),delimiter='\t'))
locales=list(phrases[0])[1:]
cfg['localized_commands']={l:{r['intent']:r[l] for r in phrases} for l in locales}
cfg['localized_replies']={l:{r['intent']:r[l] for r in replies} for l in locales}
# Use deterministic canonical aliases for all intents (including conversation).
cfg['global_canonical_aliases']={r[l]:r['intent'] for l in locales for r in phrases}
cfg['speech_locale_tags']={'en':'en-US','ta':'ta-IN','tanglish':'ta-IN','hi':'hi-IN','es':'es-ES','fr':'fr-FR','de':'de-DE','pt':'pt-BR','ar':'ar-SA','ja':'ja-JP','zh':'zh-CN','ko':'ko-KR','id':'id-ID'}
dst.write_text(json.dumps(cfg,ensure_ascii=False,indent=2))
regional=list(csv.DictReader((root/'regional_replies.tsv').open(),delimiter='\t'))
for l in ['ta','tanglish']:
    cfg['localized_replies'][l]={r['intent']:r[l] for r in regional}
    cfg['localized_commands'][l]={}
for line in (root/'dataset_base.tsv').read_text().splitlines():
    if line.startswith('#'):continue
    intent,phrase,_=line.split('|')
    examples=phrase.split(';')
    tamil=next((p for p in examples if any('\u0B80'<=c<='\u0BFF' for c in p)), examples[0])
    cfg['localized_commands']['ta'][intent]=tamil
    cfg['localized_commands']['tanglish'][intent]=examples[0]
dst.write_text(json.dumps(cfg,ensure_ascii=False,indent=2))
