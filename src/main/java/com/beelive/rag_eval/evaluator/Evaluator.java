package com.beelive.rag_eval.evaluator;

import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.model.MetricResult;

public interface Evaluator{
    public MetricResult evaluate(LLMTestCase testCase, double threshold);

    public String getMetricName();
}
