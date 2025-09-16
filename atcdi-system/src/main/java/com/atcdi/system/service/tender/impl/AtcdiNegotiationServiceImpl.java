package com.atcdi.system.service.tender.impl;

import com.atcdi.system.domain.tender.AtcdiNegotiation;
import com.atcdi.system.mapper.tender.AtcdiNegotiationMapper;
import com.atcdi.system.service.tender.AtcdiNegotiationService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AtcdiNegotiationServiceImpl implements AtcdiNegotiationService {

    @Resource
    private AtcdiNegotiationMapper negotiationMapper;

    @Override
    public List<AtcdiNegotiation> getListByProjectId(String projectId) {
        return negotiationMapper.selectListByProjectId(projectId);
    }

    @Override
    public void saveNegotiation(AtcdiNegotiation negotiation) {
        negotiationMapper.insertNegotiation(negotiation);
    }
}
