package com.atcdi.xcsc.consumer;

import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.domain.FileProcessMessage;
import com.atcdi.xcsc.domain.FileProcessResult;
import com.atcdi.xcsc.mapper.FilePathMappingMapper;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.service.ISysFileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.File;

@Component
@Slf4j
@RequiredArgsConstructor
public class FileProcessConsumer {
    @Autowired
    private final ISysFileService sysFileService;
    @Autowired
    private final IFilePathMappingService filePathMappingService;
    @Autowired
    private FilePathMappingMapper filePathMappingMapper;

    /**
     * 监听文件处理队列，异步执行转码和上传
     */
    @RabbitListener(queues = "${rabbit.queue.file-process}")
    public void processFile(FileProcessMessage message) {
        log.info("开始异步处理文件：{}", message.getOriginalFilename());

        try {
            // 执行异步处理
            FileProcessResult result = sysFileService.processFileAsync(message);

            // 更新数据库状态
            FilePathMapping mapping = new FilePathMapping();
            mapping.setId((int)message.getFileMappingId());
            mapping.setMinioPath(result.getFileAccessUrl());
            mapping.setCoverPath(result.getCoverAccessUrl());

            filePathMappingService.updateFilePathMapping(mapping);

            if (result.isSuccess()) {
                log.info("文件处理成功：{}", message.getOriginalFilename());
            } else {
                log.error("文件处理失败：{}，原因：{}", message.getOriginalFilename(), result.getMessage());
            }

        } catch (Exception e) {
            log.error("异步处理文件异常", e);

            // 更新为失败状态
            FilePathMapping mapping = new FilePathMapping();
            mapping.setId(message.getFileMappingId());
            mapping.setRemark("处理异常：" + e.getMessage());

            filePathMappingService.updateFilePathMapping(mapping);
        }
    }
}
