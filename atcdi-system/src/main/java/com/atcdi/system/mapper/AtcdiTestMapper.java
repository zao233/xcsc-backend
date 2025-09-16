package com.atcdi.system.mapper;

import com.atcdi.common.annotation.DataSource;
import com.atcdi.common.enums.DataSourceType;
import com.atcdi.system.domain.AtcdiTest;

import java.util.List;

public interface AtcdiTestMapper {

    @DataSource(DataSourceType.SQLSERVER)
    List<AtcdiTest> selectTest(AtcdiTest atcdiTest);
}
