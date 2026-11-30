package co.edu.itp.svu.config.dbmigrations;

import co.edu.itp.svu.domain.Authority;
import co.edu.itp.svu.security.AuthoritiesConstants;
import io.mongock.api.annotations.ChangeUnit;
import io.mongock.api.annotations.Execution;
import io.mongock.api.annotations.RollbackExecution;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

@ChangeUnit(id = "v018-add-pqrsd-reports-authority", order = "018", author = "keliumJU")
public class V018_AddPqrsdReportsAuthority {

    private final MongoTemplate mongoTemplate;

    public V018_AddPqrsdReportsAuthority(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Execution
    public void addAuthority() {
        String role = AuthoritiesConstants.PQRSD_REPORTS;
        Query query = Query.query(Criteria.where("_id").is(role));
        Update update = new Update().setOnInsert("_id", role);

        mongoTemplate.upsert(query, update, Authority.class);
    }

    @RollbackExecution
    public void rollback() {
        // Preserve the authority because it may already exist or be assigned to users.
    }
}
