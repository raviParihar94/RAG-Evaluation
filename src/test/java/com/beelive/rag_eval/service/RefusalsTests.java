package com.beelive.rag_eval.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefusalsTests {

    @ParameterizedTest
    @ValueSource(strings = {
            "I do not have enough relevant source information to answer this question.",
            "I do not have enough reliable information in my sources to answer this question. The following...",
            "I don\u2019t have enough information to answer that.",
            "The context does not contain any information about salaries.",
            "I cannot answer this question based on the documents.",
            "I'm unable to determine the date from the provided context.",
            "The office address is not mentioned in the provided context.",
            "There is no information about this in the documents.",
            // Answers produced by llama3.2
            "I cannot provide an answer to that question based on the provided context, as it does not mention the CEO.",
            "I cannot provide information about a CEO's salary as it is not present in the provided documents.",
            "I cannot find any information about the CEO's salary in the provided documents."})
    void recognisesRefusals(String answer) {
        assertTrue(Refusals.isRefusal(answer));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Employees receive 20 days of leave.",
            "Staff who cannot answer calls must set an away message.",
            "Contractors do not have paid leave.",
            "The fee is not included in the price.",
            " "})
    void acceptsAnswers(String answer) {
        assertFalse(Refusals.isRefusal(answer));
    }
}
