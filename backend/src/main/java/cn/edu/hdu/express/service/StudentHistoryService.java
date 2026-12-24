package cn.edu.hdu.express.service;

import cn.edu.hdu.express.repository.StudentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class StudentHistoryService implements StudentParcelPort {
    private final StudentRepository records;

    public StudentHistoryService(StudentRepository records) { this.records = records; }

    @Override
    @Transactional(readOnly = true)
    public History history(String inboundId) { return records.history(inboundId); }

    // REQ-002已持有包裹锁并写入退件时间，更新申请时复核归属和目标状态。
    @Override
    public void startReturn(String inbound, String id, String request, OffsetDateTime time) {
        records.advance(inbound, id, request, "PENDING_RETURN", "RETURNING");
    }

    @Override
    public void finishReturn(String inbound, String id, String request, OffsetDateTime time) {
        records.advance(inbound, id, request, "RETURNING", "RETURNED");
    }

    @Override
    public String endByCorrection(String inbound, String oldId, String correction,
                                  String operator, OffsetDateTime time) {
        return records.end(inbound, oldId, correction, operator, time.toLocalDateTime());
    }
}
