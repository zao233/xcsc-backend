package com.atcdi.xcsc.controller;

import com.atcdi.common.annotation.Anonymous;
import com.atcdi.common.annotation.Log;
import com.atcdi.common.core.controller.BaseController;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.common.enums.BusinessType;
import com.atcdi.common.utils.poi.ExcelUtil;
import com.atcdi.xcsc.domain.FolderPath;
import com.atcdi.xcsc.service.IFolderPathService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 文件夹逻辑
 *
 *
 * 1.
 *
 * @author atcdi
 * @date 2025-09-26
 */
@RestController
@RequestMapping("/folder")
public class FolderPathController extends BaseController {
    @Autowired
    private IFolderPathService iFolderPathService;

    /**
     * 查询文件夹列表
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:folderPath:list')")
    @GetMapping("/list")
//    @Anonymous
    public AjaxResult list(FolderPath folderPath) {
        List<FolderPath> list = iFolderPathService.selectFolderPathList(folderPath);
        return success(list);
    }

    /**
     * 导出文件夹列表
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:folderPath:export')")
    @PostMapping("/export")
    @Anonymous
    public void export(HttpServletResponse response, FolderPath folderPath) {
        List<FolderPath> list = iFolderPathService.selectFolderPathList(folderPath);
        ExcelUtil<FolderPath> util = new ExcelUtil<FolderPath>(FolderPath.class);
        util.exportExcel(response, list, "文件夹数据");
    }

    /**
     * 获取文件夹详细信息
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:folderPath:query')")
    @GetMapping(value = "/{id}")
    @Anonymous
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(iFolderPathService.selectFolderPathById(id));
    }

    /**
     * 新增文件夹
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:folderPath:add')")
    @Log(title = "新增文件夹", businessType = BusinessType.INSERT)
    @PostMapping
    @Anonymous
    public AjaxResult add(@RequestBody FolderPath folderPath) throws Exception{
        return toAjax(iFolderPathService.insertFolderPath(folderPath));
    }

    /**
     * 修改文件夹
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:folderPath:edit')")
    @Log(title = "修改文件夹", businessType = BusinessType.UPDATE)
    @PutMapping
    @Anonymous
    public AjaxResult edit(@RequestBody FolderPath folderPath) throws Exception{
        return toAjax(iFolderPathService.updateFolderPath(folderPath));
    }

    /**
     * 删除文件夹
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:folderPath:remove')")
    @Log(title = "删除文件夹", businessType = BusinessType.DELETE)
    @DeleteMapping("/{bizIds}")
    @Anonymous
    public AjaxResult remove(@PathVariable String[] bizIds) throws Exception{
        return toAjax(iFolderPathService.deleteFolderPathByBizIds(bizIds));
    }
}
