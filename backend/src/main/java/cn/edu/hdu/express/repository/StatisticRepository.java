package cn.edu.hdu.express.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class StatisticRepository {
    private final JdbcTemplate db;

    public StatisticRepository(JdbcTemplate db) {
        this.db = db;
    }

    public record IndicatorRow(
            String code, String name, String type, String unit, String caliberText, int sortNo) {}

    public List<String> viewRoles() {
        return db.queryForList(
                "SELECT role_code FROM statistic_view_role ORDER BY role_code", String.class);
    }

    public List<IndicatorRow> indicators() {
        return db.query(
                """
                SELECT indicator_code, indicator_name, indicator_type, unit, caliber_text, sort_no
                FROM statistic_indicator ORDER BY sort_no ASC
                """,
                (rs, index) ->
                        new IndicatorRow(
                                rs.getString("indicator_code"),
                                rs.getString("indicator_name"),
                                rs.getString("indicator_type"),
                                rs.getString("unit"),
                                rs.getString("caliber_text"),
                                rs.getInt("sort_no")));
    }

    public Optional<IndicatorRow> indicator(String code) {
        return db.query(
                        """
                        SELECT indicator_code, indicator_name, indicator_type, unit, caliber_text, sort_no
                        FROM statistic_indicator WHERE indicator_code = ?
                        """,
                        (rs, index) ->
                                new IndicatorRow(
                                        rs.getString("indicator_code"),
                                        rs.getString("indicator_name"),
                                        rs.getString("indicator_type"),
                                        rs.getString("unit"),
                                        rs.getString("caliber_text"),
                                        rs.getInt("sort_no")),
                        code)
                .stream()
                .findFirst();
    }
}
