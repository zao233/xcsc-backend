package com.atcdi.system.service.tender;

import com.atcdi.system.domain.tender.AtcdiNegotiation;

import java.util.List;

public interface AtcdiNegotiationService {

    List<AtcdiNegotiation> getListByProjectId(String projectId);

    void saveNegotiation(AtcdiNegotiation negotiation);

}
