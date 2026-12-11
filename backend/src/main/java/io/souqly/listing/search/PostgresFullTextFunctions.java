package io.souqly.listing.search;

import org.hibernate.boot.model.FunctionContributions;
import org.hibernate.boot.model.FunctionContributor;
import org.hibernate.type.StandardBasicTypes;

/**
 * Teaches Hibernate two PostgreSQL full-text functions, so they can be used from the Criteria
 * API and therefore combined with the rest of the filters in a single {@code Specification}.
 *
 * <p>Without this, a keyword search would have to be a hand-written native query, and every
 * optional filter (category, price, governorate) would become string concatenation — the usual
 * road to an injection bug. Registering the functions keeps one type-safe query builder for
 * everything.
 *
 * <p>{@code websearch_to_tsquery} is the parser to use for input typed by a person: it accepts
 * quoted phrases, {@code or} and a leading {@code -} to exclude, and — unlike {@code to_tsquery}
 * — it never throws on malformed input such as a stray {@code &}.
 *
 * <p>Registered through {@code META-INF/services/org.hibernate.boot.model.FunctionContributor}.
 */
public class PostgresFullTextFunctions implements FunctionContributor {

    /** {@code fts_matches(searchVector, 'query')} → does this row match at all? */
    public static final String MATCHES = "fts_matches";

    /** {@code fts_rank(searchVector, 'query')} → how well does it match, for ordering. */
    public static final String RANK = "fts_rank";

    static final String TEXT_SEARCH_CONFIG = "simple";

    @Override
    public void contributeFunctions(FunctionContributions contributions) {
        var registry = contributions.getFunctionRegistry();
        var types = contributions.getTypeConfiguration().getBasicTypeRegistry();

        registry.registerPattern(
                MATCHES,
                "(?1 @@ websearch_to_tsquery('" + TEXT_SEARCH_CONFIG + "', ?2))",
                types.resolve(StandardBasicTypes.BOOLEAN));

        registry.registerPattern(
                RANK,
                "ts_rank(?1, websearch_to_tsquery('" + TEXT_SEARCH_CONFIG + "', ?2))",
                types.resolve(StandardBasicTypes.FLOAT));
    }
}
