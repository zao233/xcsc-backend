package com.atcdi.xcsc.controller;

import com.atcdi.common.core.controller.BaseController;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.xcsc.service.ISysFileService;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;


/**
 * 文件请求处理
 *
 * @author Alex
 */
@RestController
@RequestMapping("/minio")
public class FileController extends BaseController {

    private static final Logger log = LoggerFactory.getLogger(FileController.class);

    @Autowired
    private ISysFileService sysFileService;

    @Autowired
    private MinioClient minioClient;


    /**
     * 查询桶名称
     *
     * @param bucketName
     * @return
     */
    @GetMapping("/bucket")
    public AjaxResult bucket(String bucketName) {
        return toAjax(sysFileService.existBucket(bucketName));

    }


    /**
     * @param file 文件信息
     * @return
     */
    @PostMapping("/upload/head")
    public AjaxResult uploadHead(@RequestParam("file") MultipartFile file) {
        Object upload = sysFileService.uploadFile(file, "head/images/" + UUID.randomUUID());
        return success(upload);
    }

    /**
     * @param filePath 文件固定路径
     * @return
     */
    @GetMapping("/download")
    public ResponseEntity<byte[]> download(@RequestParam String filePath) throws Exception {
        ResponseEntity<byte[]> download = sysFileService.download(filePath);
        if (StringUtils.isEmpty(filePath)) {
            throw new Exception("文件路径为空！！！");
        }
        return download;

    }

    /**
     * 后端代理读取私有 MinIO 对象并以流方式写回前端（用于静态资源展示/预览）。
     *
     * 说明：
     * - 前端传 filePath（桶内 object key，非完整 http 地址）。
     * - 会透传 Range（视频拖拽等场景）。
     * - 支持前端把 bucketName 一起传入（便于兼容你原来的直连URL结构）。
     *
     * 示例：GET /minio/proxy?bucketName=xcsc&filePath=images/2026/03/a.jpg
     */
    @GetMapping("/proxy")
    public void proxy(@RequestParam("bucketName") String bucketName,
                      @RequestParam("filePath") String filePath,
                      HttpServletRequest request,
                      HttpServletResponse response) {
        if (StringUtils.isAnyBlank(filePath, bucketName)) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            return;
        }
//        String decodedBucket = bucketName;
//        String objectKey = filePath;

        String decodedBucket = URLDecoder.decode(bucketName, StandardCharsets.UTF_8);
        filePath = filePath.replace("+", "%2B");
        String objectKey = URLDecoder.decode(filePath, StandardCharsets.UTF_8);
//        objectKey = URLDecoder.decode(objectKey, StandardCharsets.UTF_8);
        String range = request.getHeader(HttpHeaders.RANGE);

        try {
            // 1. 获取文件元信息
            StatObjectResponse stat = minioClient.statObject(
                    StatObjectArgs.builder().bucket(decodedBucket).object(objectKey).build()
            );

            // 2. 设置基础响应头
            String contentType = StringUtils.defaultIfBlank(stat.contentType(), MediaType.APPLICATION_OCTET_STREAM_VALUE);
            response.setHeader(HttpHeaders.CONTENT_TYPE, contentType);
            response.setHeader(HttpHeaders.CACHE_CONTROL, "private, max-age=300");
            response.setHeader(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                    "Content-Range, Accept-Ranges, Content-Length, Content-Type");
            response.setHeader(HttpHeaders.ACCEPT_RANGES, "bytes");

            GetObjectArgs.Builder getBuilder = GetObjectArgs.builder()
                    .bucket(decodedBucket)
                    .object(objectKey);

            // 3. 处理分片 Range
            long fileSize = stat.size();
            if (StringUtils.isNotBlank(range) && range.startsWith("bytes=")) {
                long start, end;
                String spec = range.substring("bytes=".length()).trim();
                String[] parts = spec.split("-", 2);
                String startStr = parts[0].trim();
                String endStr = parts.length > 1 ? parts[1].trim() : "";

                if (StringUtils.isBlank(startStr)) {
                    long suffixLen = Long.parseLong(endStr);
                    start = Math.max(0, fileSize - suffixLen);
                    end = fileSize - 1;
                } else {
                    start = Long.parseLong(startStr);
                    end = StringUtils.isBlank(endStr) ? (fileSize - 1) : Long.parseLong(endStr);
                    end = Math.min(end, fileSize - 1);
                }

                // 范围非法
                if (start < 0 || start >= fileSize || end < start) {
                    response.setStatus(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE.value());
                    response.setHeader(HttpHeaders.CONTENT_RANGE, "bytes */" + fileSize);
                    return;
                }

                long length = end - start + 1;
                getBuilder.offset(start).length(length);

                response.setStatus(HttpStatus.PARTIAL_CONTENT.value());
                response.setHeader(HttpHeaders.CONTENT_RANGE, String.format("bytes %d-%d/%d", start, end, fileSize));
                response.setHeader(HttpHeaders.CONTENT_LENGTH, String.valueOf(length));
            } else {
                response.setStatus(HttpStatus.OK.value());
                response.setHeader(HttpHeaders.CONTENT_LENGTH, String.valueOf(fileSize));
            }

            // 4. 流式传输（优化版，分步拷贝，更容易捕获断开异常）
            try (InputStream in = minioClient.getObject(getBuilder.build());
                 OutputStream out = response.getOutputStream()) {

                byte[] buffer = new byte[8192]; // 8K 缓冲区
                int len;
                while ((len = in.read(buffer)) != -1) {
                    out.write(buffer, 0, len);
                }
                out.flush();
            }

        } catch (IOException e) {
            // ✅ 关键：客户端断开连接（ClientAbortException），只打印简易日志，不打堆栈
            if (e.getClass().getSimpleName().contains("ClientAbort")
                    || e.getMessage().contains("你的主机中的软件中止了一个已建立的连接")
                    || e.getMessage().contains("Connection reset by peer")
                    || e.getMessage().contains("Broken pipe")) {
                log.debug("客户端主动断开连接，文件传输中断：bucket={}, key={}", decodedBucket, objectKey);
            } else {
                // 真正的 IO 异常（MinIO 故障、服务器网络问题）才记录 warn
                log.warn("文件流传输IO异常：bucket={}, key={}, err={}", decodedBucket, objectKey, e.getMessage());
                response.setStatus(HttpStatus.INTERNAL_SERVER_ERROR.value());
            }
        } catch (Exception e) {
            // 文件不存在、权限等异常
            log.warn("MinIO代理失败：bucket={}, key={}, err={}", decodedBucket, objectKey, e.getMessage());
            response.setStatus(HttpStatus.NOT_FOUND.value());
        }
    }

    /**
     * 获取带时效签名的临时预览URL。
     * @param filePath 桶内对象Key（不是完整http地址）
     */
    @GetMapping("/getPreviewUrl")
    public AjaxResult getPreviewUrl(@RequestParam String filePath) {
        String previewUrl = sysFileService.getPreviewUrl(filePath);
        return success(previewUrl);
    }

    /**
     * 根据桶名称和文件完整路径删除文件
     *
     * @param filePath
     * @return
     */
    @DeleteMapping("/removeObjects")
    public AjaxResult removeObjects(@RequestBody List<String> filePath) {
        Boolean results = sysFileService.removeObjects(filePath);
        return toAjax(results);
    }

}
