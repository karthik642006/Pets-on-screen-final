import unittest
from demo import respond,model
class Tests(unittest.TestCase):
    def test_explicit(self):
        for phrase,label in [('dance','DANCE'),('குதி','JUMP'),('ice ring podu','THEME_ICE'),('stop the emote','STOP'),('bring the car','EMOTE_CAR')]:
            with self.subTest(phrase=phrase):
                r=respond(phrase)
                self.assertEqual(r['intent'],label)
                self.assertFalse(r['requiresConfirmation'])
                self.assertIsNotNone(r['action'])
    def test_unknown_does_not_auto_execute(self):
        for phrase in ['book a flight','delete my files','do not dance','கணினி நிரல் எழுது','zzzzzzz','']:
            r=respond(phrase)
            self.assertTrue(r['action'] is None or r['requiresConfirmation'],phrase)
    def test_greeting(self):
        r=respond('hello')
        self.assertEqual(r['intent'],'GREETING')
        self.assertIsNone(r['action'])
    def test_unseen_command(self):
        r=respond('can you dance')
        self.assertEqual(r['intent'],'DANCE')
        self.assertTrue(r['requiresConfirmation'])
if __name__=='__main__': unittest.main()
