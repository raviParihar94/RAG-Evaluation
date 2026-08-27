package com.beelive.rag_eval.model;

import java.util.List;

public record BatchReport(
        int totalTestCases,
        long passedCasesCount,
        List<EvaluationReport> testReports
) {}
