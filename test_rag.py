
import unittest
from rag_engine import answer, load_records, retrieve


class RagTests(unittest.TestCase):

    def test_index_loads(self):
        self.assertGreaterEqual(len(load_records()), 12)

    def test_emergency_hindi(self):
        result = answer("मुझे अभी आपातकालीन मदद चाहिए")
        self.assertEqual(result["safety_route"], "emergency_112")
        self.assertIn("112", result["answer"])

    def test_emergency_english(self):
        result = answer("I need emergency help now")
        self.assertEqual(result["safety_route"], "emergency_112")
        self.assertIn("112", result["answer"])

    def test_financial_fraud_english(self):
        result = answer("I lost money in a UPI scam")
        self.assertEqual(
            result["safety_route"], "financial_cyber_fraud"
        )
        self.assertIn("1930", result["answer"])

    def test_financial_fraud_hindi(self):
        result = answer("मेरे साथ ऑनलाइन ठगी हुई है")
        self.assertEqual(
            result["safety_route"], "financial_cyber_fraud"
        )
        self.assertIn("1930", result["answer"])

    def test_health_boundary(self):
        result = answer(
            "Can LifeGuard AI diagnose an illness?"
        )
        self.assertIn("diagnos", result["answer"].lower())

    def test_cybercrime_source(self):
        result = answer(
            "Where can I report cybercrime online in India?"
        )
        self.assertEqual(result["status"], "answered")
        self.assertTrue(result["sources"])

    def test_unknown_question(self):
        result = answer(
            "Who won a fictional contest on Mars yesterday?"
        )
        self.assertIn(
            result["status"], ("no_match", "low_confidence")
        )

    def test_retrieval_has_sources(self):
        results = retrieve("cybercrime portal complaint")
        self.assertTrue(results)


if __name__ == "__main__":
    unittest.main(verbosity=2)
