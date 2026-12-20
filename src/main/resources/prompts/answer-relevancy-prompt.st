Evaluate how relevant the answer is to the user input.

User input:
{input}

Answer:
{actualOutput}

Return only valid JSON with this exact shape:
\{"score": <number between 0.0 and 1.0>, "reason": "brief explanation"\}

The score must be a number between 0.0 and 1.0. Score 1.0 when the answer directly and sufficiently addresses the input, and score 0.0 when it is unrelated.
