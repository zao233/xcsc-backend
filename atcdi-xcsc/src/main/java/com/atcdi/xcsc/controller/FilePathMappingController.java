package com.atcdi.xcsc.controller;

import com.atcdi.common.annotation.Anonymous;
import com.atcdi.common.core.controller.BaseController;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.common.utils.poi.ExcelUtil;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.service.ISysFileService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 文件逻辑
 *
 * @author atcdi
 * @date 2025-09-26
 */
@RestController
@RequestMapping("/file")
public class FilePathMappingController extends BaseController {
    @Autowired
    private IFilePathMappingService filePathMappingService;
    @Autowired
    private ISysFileService sysFileService;

    /**
     * 查询文件列表
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:list')")
    @GetMapping("/list")
    @Anonymous
    public AjaxResult list(FilePathMapping FilePathMapping) {
        List<FilePathMapping> list = filePathMappingService.selectFilePathMappingList(FilePathMapping);
        return success(list);
    }

    /**
     * 手动出发AI标注
     *
     * @return
     */
    @GetMapping("/handle")
    @Anonymous
    public AjaxResult handleAi(FilePathMapping FilePathMapping) {
        List<FilePathMapping> filePathMappingList = filePathMappingService.selectFilePathMappingAnnotation(FilePathMapping);
        return success(filePathMappingList);
    }

    /**
     * 导出文件列表
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:export')")
    @PostMapping("/export")
    @Anonymous
    public void export(HttpServletResponse response, FilePathMapping FilePathMapping) {
        List<FilePathMapping> list = filePathMappingService.selectFilePathMappingList(FilePathMapping);
        ExcelUtil<FilePathMapping> util = new ExcelUtil<FilePathMapping>(FilePathMapping.class);
        util.exportExcel(response, list, "文件数据");
    }

    /**
     * 获取文件详细信息
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:query')")
    @GetMapping(value = "/{id}")
    @Anonymous
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(filePathMappingService.selectFilePathMappingById(id));
    }

    /**
     * 新增文件
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:add')")
    @PostMapping
    @Anonymous
    public AjaxResult add(@RequestBody FilePathMapping FilePathMapping) {
        return toAjax(filePathMappingService.insertFilePathMapping(FilePathMapping));
    }

    /**
     * 修改文件
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:edit')")
    @PutMapping
    @Anonymous
    public AjaxResult edit(@RequestBody FilePathMapping FilePathMapping) {
        return toAjax(filePathMappingService.updateFilePathMapping(FilePathMapping));
    }

    /**
     * 删除文件
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:remove')")
    @DeleteMapping("/{ids}")
    @Anonymous
    public AjaxResult remove(@PathVariable Long[] ids) {
        List<String> filePath = new ArrayList<>();
        for (Long id : ids) {
            FilePathMapping filePathMapping = filePathMappingService.selectFilePathMappingById(id);
            String url = filePathMapping.getMinioPath();
            // 固定前缀（需移除的部分）
            String prefix = "http://172.16.133.149:9000/xcsc/";
            // 移除前缀，保留目标字符串
            String path = url.replaceFirst(prefix, "");
            filePath.add(path);
        }
        boolean minioDeleteSuccess = sysFileService.removeObjects(filePath);
        if (!minioDeleteSuccess) {
            // MinIO删除失败，返回明确错误信息
            return AjaxResult.error("MinIO文件删除失败，请检查文件路径或MinIO连接");
        }
        return toAjax(filePathMappingService.deleteFilePathMappingByIds(ids));
    }

    /**
     * 批量上传
     *
     * @param files
     * @return
     * @throws Exception
     */
    @PostMapping("/uploads")
    @Anonymous
    public AjaxResult uploadFiles(@RequestParam("files") MultipartFile[] files,
                                  @RequestParam("folderId") String folderId,
                                  @RequestParam("folderPath") String folderPath
    ) {
        // 上传文件路径
        List<FilePathMapping> filePathMappingList = new ArrayList<>();
        for (MultipartFile file : files) {
            String upload = sysFileService.uploadFile(file, folderPath + "/" + file.getOriginalFilename());
            String name = file.getOriginalFilename();
            FilePathMapping mapping = new FilePathMapping();
            mapping.setCreateTime(new Date());
            mapping.setMinioPath(upload);
            mapping.setFolderId(folderId);
            mapping.setAnnotationStatus("0");
            mapping.setCreateBy(getUsername());
            mapping.setFileName(name);
            filePathMappingList.add(mapping);
        }
        int i = filePathMappingService.insertBatchFilePathMapping(filePathMappingList);
        return success(i);
    }
}
