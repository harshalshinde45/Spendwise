import React, { useState, useEffect } from 'react';
import { Sparkles, TrendingUp, Target, AlertCircle, RefreshCw } from 'lucide-react';
import { aiService } from '../services/aiService';
import { formatMonthReadable } from '../utils/dates';
import './AiInsightsCard.css';

export function AiInsightsCard({ selectedMonth, hasExpenses }) {
  const [data, setData] = useState(null);
  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState(null);

  // Reset cached report when month changes
  useEffect(() => {
    setData(null);
    setError(null);
  }, [selectedMonth]);

  const handleAnalyze = async () => {
    if (isLoading) return;
    setIsLoading(true);
    setError(null);
    try {
      const result = await aiService.getSpendingInsights(selectedMonth);
      setData(result);
    } catch (err) {
      setError(
        err.message || 'Unable to generate AI spending analysis right now. Please try again later.'
      );
    } finally {
      setIsLoading(false);
    }
  };

  const monthLabel = formatMonthReadable(selectedMonth);

  return (
    <section className="card ai-insights-card" aria-label="AI Financial Analyst">
      <div className="ai-insights-header">
        <div className="ai-insights-title-group">
          <div className="ai-insights-badge">
            <Sparkles size={16} aria-hidden="true" />
          </div>
          <div>
            <h3 className="ai-insights-heading">AI Spending Analyst</h3>
            <p className="ai-insights-subtitle">
              Personalized spending insights &amp; budget targets for {monthLabel} powered by Gemini
            </p>
          </div>
        </div>

        <button
          type="button"
          className="ai-analyze-btn"
          onClick={handleAnalyze}
          disabled={isLoading || !hasExpenses}
          title={hasExpenses ? 'Run AI analysis on this month' : 'Add expenses first to analyze'}
        >
          {isLoading ? (
            <>
              <RefreshCw size={15} className="ai-spin" aria-hidden="true" />
              <span>Analyzing...</span>
            </>
          ) : (
            <>
              <Sparkles size={15} aria-hidden="true" />
              <span>{data ? 'Refresh Insights' : 'Analyze My Spending'}</span>
            </>
          )}
        </button>
      </div>

      {error && (
        <div className="ai-insights-error" role="alert">
          <AlertCircle size={16} aria-hidden="true" />
          <span>{error}</span>
        </div>
      )}

      {!data && !isLoading && !error && (
        <p className="ai-insights-placeholder">
          {hasExpenses
            ? `Click "Analyze My Spending" to generate tailored observations and category budget targets from your ${monthLabel} transactions.`
            : `Record at least one expense in ${monthLabel} to unlock AI spending analysis.`}
        </p>
      )}

      {data && (
        <div className="ai-insights-body">
          {data.summary && <p className="ai-summary-text">{data.summary}</p>}

          {data.insights?.length > 0 && (
            <div className="ai-subsection">
              <h4 className="ai-subsection-title">
                <TrendingUp size={15} aria-hidden="true" />
                <span>Key Spending Observations</span>
              </h4>
              <ul className="ai-insights-list">
                {data.insights.map((item, idx) => (
                  <li key={idx}>{item}</li>
                ))}
              </ul>
            </div>
          )}

          {data.budgetRecommendations?.length > 0 && (
            <div className="ai-subsection">
              <h4 className="ai-subsection-title">
                <Target size={15} aria-hidden="true" />
                <span>Recommended Category Budgets</span>
              </h4>
              <div className="ai-rec-grid">
                {data.budgetRecommendations.map((rec, idx) => (
                  <div key={idx} className="ai-rec-card">
                    <div className="ai-rec-top">
                      <span className="ai-rec-category">{rec.category}</span>
                      {typeof rec.suggestedLimitINR === 'number' && (
                        <span className="ai-rec-target">
                          ₹{rec.suggestedLimitINR.toLocaleString('en-IN')}/mo
                        </span>
                      )}
                    </div>
                    <p className="ai-rec-rationale">{rec.rationale}</p>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>
      )}
    </section>
  );
}
