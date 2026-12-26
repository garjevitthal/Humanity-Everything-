import unittest
from rag_engine import answer, retrieve

class RagTests(unittest.TestCase):
    def test_emergency_hindi_routes_112(self):
        result = answer('मुझे अभी आपातकालीन मदद चाहिए')
        self.assertEqual(result['safety_route'], 'emergency_112')
        self.assertIn('112', result['answer'])

    def test_financial_fraud_routes_1930(self):
        result = answer('I lost money in a UPI scam')
        self.assertEqual(result['safety_route'], 'financial_cyber_fraud')
        self.assertIn('1930', result['answer'])

    def test_health_boundary_retrieved(self):
        result = answer('Can LifeGuard AI diagnose an illness?')
        self.assertIn('diagnos', result['answer'].lower())

    def test_sources_returned_for_known_answer(self):
        result = answer('Where can I report cybercrime online in India?')
        self.assertEqual(result['status'], 'answered')
        self.assertTrue(result['sources'])

    def test_unknown_question_does_not_invent(self):
        result = answer('Who won a fictional contest on Mars yesterday?')
        self.assertIn(result['status'], ('no_match', 'low_confidence'))

if __name__ == '__main__':
    unittest.main(verbosity=2)
