import csv,pathlib
root=pathlib.Path(__file__).parent
base=root/'dataset_base.tsv'
if not base.exists(): (root/'dataset.tsv').rename(base)
rows=list(csv.DictReader((root/'global_phrases.tsv').open(),delimiter='\t'))
test=list(csv.DictReader((root/'global_holdout.tsv').open(),delimiter='\t'))
prefix={'hi':'कृपया ','es':'por favor ','fr':'s’il te plaît ','de':'bitte ','pt':'por favor ','ar':'من فضلك ','ja':'お願い、','zh':'请','ko':'부탁해 ','id':'tolong '}
extra={r['intent']:[r[k] for k in prefix]+[prefix[k]+r[k] for k in prefix] for r in rows}
lines=[]
for line in base.read_text().splitlines():
    if line.startswith('#'): continue
    label,a,b=line.split('|')
    a+=';'+';'.join(extra[label]); b+=''.join(';'+r['text'] for r in test if r['intent']==label)
    lines.append('|'.join([label,a,b]))
(root/'dataset.tsv').write_text('# original and multilingual training | held-out\n'+'\n'.join(lines)+'\n')
