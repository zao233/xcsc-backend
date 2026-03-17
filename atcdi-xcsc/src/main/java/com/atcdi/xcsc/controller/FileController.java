package com.atcdi.xcsc.controller;

import com.atcdi.common.core.controller.BaseController;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.xcsc.service.ISysFileService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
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

    @Autowired
    private ISysFileService sysFileService;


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
