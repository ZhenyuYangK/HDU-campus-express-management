package cn.edu.hdu.express.service;

import cn.edu.hdu.express.common.exception.ApiException;
import cn.edu.hdu.express.dto.response.InboundResponses.Receipt;
import cn.edu.hdu.express.dto.response.InboundResponses.Result;
import cn.edu.hdu.express.entity.Role;
import cn.edu.hdu.express.repository.InboundRepository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.*;
import java.util.function.Function;

@Component
public class InboundTransactions {
    private final TransactionTemplate tx;
    private final SessionAccess sessions;
    private final InboundRepository records;
    private final ObjectMapper json;
    private final Clock clock;

    InboundTransactions(
            PlatformTransactionManager manager,
            SessionAccess sessions,
            InboundRepository records,
            ObjectMapper json,
            Clock clock) {
        this.sessions = sessions;
        this.records = records;
        this.json = json;
        this.clock = clock;
        tx = new TransactionTemplate(manager);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public record Actor(String id, OffsetDateTime time) {
        LocalDateTime local() {
            return time.toLocalDateTime();
        }
    }

    // A code collision retries the entire transaction, including ownership lookup and number
    // reservation.
    Result run(
            SessionAccess.Principal principal,
            String action,
            String key,
            Object payload,
            Function<Actor, Result> work) {
        if (key == null || !key.matches("[A-Za-z0-9_-]{1,64}"))
            throw ApiException.invalid("submissionId", "请提供有效提交标识");
        byte[] digest;
        try {
            digest = MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(payload));
        } catch (NoSuchAlgorithmException | JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
        for (int attempt = 0; attempt < 8; attempt++) {
            try {
                return tx.execute(
                        status -> {
                            sessions.require(principal, true, false, Role.staff);
                            String actor = principal.accountId();
                            String saved = records.reserve(actor, action, key, digest);
                            try {
                                if (saved != null) {
                                    Receipt receipt =
                                            json.readerFor(Receipt.class)
                                                    .without(
                                                            DeserializationFeature
                                                                    .ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                                                    .readValue(saved);
                                    return new Result(receipt, false);
                                }
                                var now =
                                        clock.instant().atOffset(ZoneOffset.ofHours(8)).withNano(0);
                                Result result = work.apply(new Actor(actor, now));
                                records.save(
                                        actor,
                                        action,
                                        key,
                                        json.writeValueAsString(result.receipt()));
                                return result;
                            } catch (JsonProcessingException e) {
                                throw new IllegalStateException(e);
                            }
                        });
            } catch (DuplicateKeyException duplicate) {
                String cause = duplicate.getMostSpecificCause().getMessage();
                if (action.equals("register") && cause.contains("uq_inbound_code")) continue;
                if (cause.contains("uq_inbound_open"))
                    throw ApiException.conflict("trackingNo", "该公司已有相同运单号的未办结包裹");
                throw ApiException.conflict("记录已存在，请刷新后核对");
            }
        }
        throw ApiException.unavailable("生成取件码失败，请重试");
    }
}
