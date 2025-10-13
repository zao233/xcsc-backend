package com.atcdi.xcsc.controller;

import com.atcdi.common.annotation.Anonymous;
import com.atcdi.common.core.controller.BaseController;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.common.core.page.TableDataInfo;
import com.atcdi.common.utils.poi.ExcelUtil;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.service.IFilePathMappingService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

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

    /**
     * 查询文件列表
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:FilePathMapping:list')")
    @GetMapping("/list")
    @Anonymous
    public TableDataInfo list(FilePathMapping FilePathMapping) {
        startPage();
        List<FilePathMapping> list = filePathMappingService.selectFilePathMappingList(FilePathMapping);
        return getDataTable(list);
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
        return toAjax(filePathMappingService.deleteFilePathMappingByIds(ids));
    }
}
