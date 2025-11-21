package com.atcdi.xcsc.util;

import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.service.IFilePathMappingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

@Component("aiTask")
public class CornComponent {
    private static final Logger log = LoggerFactory.getLogger(CornComponent.class);
    @Autowired
    private IFilePathMappingService filePathMappingService;

    /**
     * 定时任务调用批注接口
     */
    public void batchAnnotation() {
        FilePathMapping filePathMapping = new FilePathMapping();
        filePathMapping.setAnnotationStatus("0");
        log.info("------------执行开始-------------->");
        filePathMappingService.selectFilePathMappingAnnotation(filePathMapping);
        log.info("------------执行结束-------------->");
    }

}
