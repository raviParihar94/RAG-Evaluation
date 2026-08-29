Evaluate the AI answer against the question, expected answer, retrieved context, and source IDs.

Question:
{input}

Expected answer:
{expectedOutput}

Actual answer:
{actualOutput}

Retrieved context:
{context}

Retrieved source IDs:
{sourceIds}

Return only valid JSON with this exact shape:
\{"answerCorrectness": 0.0, "faithfulness": 0.0, "answerRelevance": 0.0, "citationPrecision": 0.0, "refusalAccuracy": 0.0, "reason": "brief explanation"\}

Every score must be between 0 and 1. Score refusalAccuracy as 1 when the answer correctly refuses an unanswerable question or does not invent unsupported facts.
