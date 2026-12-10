package cn.edu.hdu.express.repository;

import cn.edu.hdu.express.dto.response.ReferenceResponses.Company;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Statement;
import java.util.List;
import java.util.Optional;

@Repository
public class ReferenceRepository {
    private static final String SELECT_COMPANIES = "SELECT company_id, company_name FROM courier_company";
    private static final RowMapper<Company> COMPANY = (row, index) ->
            new Company(row.getString("company_id"), row.getString("company_name"));

    private final JdbcTemplate jdbc;

    public ReferenceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Company> companies() {
        return jdbc.query(SELECT_COMPANIES + " ORDER BY company_id", COMPANY);
    }

    public Optional<Company> company(String id, boolean lock) {
        return jdbc.query(SELECT_COMPANIES + " WHERE company_id = CAST(? AS UNSIGNED)"
                + (lock ? " FOR UPDATE" : ""), COMPANY, id).stream().findFirst();
    }

    public Company create(String name) {
        var key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(
                    "INSERT INTO courier_company (company_name) VALUES (?)", Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, name);
            return statement;
        }, key);
        return new Company(key.getKey().toString(), name);
    }

    public void rename(String id, String name) {
        jdbc.update("UPDATE courier_company SET company_name = ? WHERE company_id = CAST(? AS UNSIGNED)", name, id);
    }

    public int delete(String id) {
        return jdbc.update("DELETE FROM courier_company WHERE company_id = CAST(? AS UNSIGNED)", id);
    }

    public List<String> locations() {
        return jdbc.queryForList("SELECT location_code FROM storage_location ORDER BY location_code", String.class);
    }
}
