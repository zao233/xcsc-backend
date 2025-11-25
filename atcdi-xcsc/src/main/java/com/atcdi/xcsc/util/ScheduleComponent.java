package com.atcdi.xcsc.util;

import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.service.IFilePathMappingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * 定时任务组件
 */
@Component("scheduleTask")
public class ScheduleComponent {
    private static final Logger log = LoggerFactory.getLogger(ScheduleComponent.class);
    @Autowired
    private IFilePathMappingService filePathMappingService;
    @Value("${ai.url_insert_milvus}")
    private String aiInsertUrl;
    @Autowired
    private RestTemplate restTemplate;

    /**
     * 定时任务调用批注接口
     */
    public void batchAnnotation() {
        FilePathMapping filePathMapping = new FilePathMapping();
        filePathMapping.setAnnotationStatus("0");
        log.info("------------ai标注定时任务执行开始-------------->");
        filePathMappingService.BatchAiAnnotationByFilePathMapping(filePathMapping);
        log.info("------------ai标注定时任务执行结束-------------->");
    }

    /**
     *  定时任务把素材加入到向量数据库：调用ai python服务接口
     */
    public void callMilvusInsert() {
        try {
            log.info("---- 定时任务开始：调用AI服务 插入向量库接口 ----");
            String result = restTemplate.getForObject(aiInsertUrl, String.class);
            log.info("AI服务 返回结果：{}", result);
        } catch (Exception e) {
            log.error("调用 AI服务 milvus_insert 接口失败！", e);
        }
    }

}
