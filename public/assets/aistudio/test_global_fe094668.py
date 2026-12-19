import csv,json,unittest,pathlib
from demo import respond,cfg
class GlobalTests(unittest.TestCase):
    def test_all_canonical_locale_phrases(self):
        rows=list(csv.DictReader(pathlib.Path('global_phrases.tsv').open(),delimiter='\t'))
        for row in rows:
            intent=row.pop('intent')
            for locale,phrase in row.items():
                with self.subTest(locale=locale,intent=intent):
                    r=respond(phrase,locale,user_name='Alex')
                    self.assertEqual(r['intent'],intent)
                    self.assertFalse(r['requiresConfirmation'])
                    expected=cfg['localized_replies'][locale].get('OK' if intent in cfg['actions'] else intent)
                    self.assertEqual(r['reply'],expected.replace('{pet}','Sheru Bhai').replace('{user}','Alex'))
    def test_all_locales(self):
        self.assertEqual(len(cfg['speech_locale_tags']),13)
        for l in cfg['speech_locale_tags']:
            if l!='en': self.assertIn('CONFIRM',cfg['localized_replies'][l])
    def test_unseen_no_auto_action(self):
        rows=list(csv.DictReader(pathlib.Path('global_holdout.tsv').open(),delimiter='\t'))
        for row in rows:
            r=respond(row['text'],row['locale'])
            self.assertTrue(r['action'] is None or r['requiresConfirmation'])
if __name__=='__main__':unittest.main()
