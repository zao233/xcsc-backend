package com.atcdi.xcsc.consumer;

import com.atcdi.common.core.domain.entity.SysUser;
import com.atcdi.common.core.domain.model.LoginUser;
import com.atcdi.xcsc.domain.FileProcessMessage;
import com.atcdi.xcsc.domain.FileProcessResult;
import com.atcdi.xcsc.mapper.FilePathMappingMapper;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.service.ISysFileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Collections;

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
    @RabbitListener(queues = "${spring.rabbitmq.queue.file-process}")
    public void processFile(FileProcessMessage message) {
        log.info("开始异步处理文件：{}", message.getOriginalFilename());

        // 在消费者线程中重建登录态，并绑定到当前线程的 SecurityContext
        UsernamePasswordAuthenticationToken authentication = null;
        try {
            SysUser sysUser = message.getLoginUser();
            if (sysUser != null) {
                LoginUser loginUser = new LoginUser(sysUser, Collections.emptySet());
                loginUser.setUserId(sysUser.getUserId());
                loginUser.setDeptId(sysUser.getDeptId());

                authentication = new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }

            // 执行异步处理
            FileProcessResult result = sysFileService.processFileAsync(message);

            if (result.isSuccess()) {
                log.info("文件处理成功：{}", message.getOriginalFilename());
            } else {
                log.error("文件处理失败：{}，原因：{}", message.getOriginalFilename(), result.getMessage());
            }
        } catch (Exception e) {
            log.error("异步处理文件异常", e);
        } finally {
            // 避免线程复用导致的上下文污染
            if (authentication != null) {
                SecurityContextHolder.clearContext();
            }
        }
    }
}
