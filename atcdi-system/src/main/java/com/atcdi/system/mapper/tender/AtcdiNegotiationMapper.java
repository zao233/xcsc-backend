package com.atcdi.system.mapper.tender;

import com.atcdi.system.domain.tender.AtcdiNegotiation;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface AtcdiNegotiationMapper {

    List<AtcdiNegotiation> selectListByProjectId(@Param("projectId")String projectId);

    void insertNegotiation(AtcdiNegotiation negotiation);
}
