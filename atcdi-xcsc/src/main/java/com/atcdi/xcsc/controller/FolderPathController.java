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
import org.springframework.security.access.prepost.PreAuthorize;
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
     * 根据公司id查询我的稿件文件夹（无权限）
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:folderPath:list')")
    @GetMapping("/listWithoutPremission")
//    @Anonymous
    public AjaxResult listWithoutPremission(FolderPath folderPath) {
        List<FolderPath> list = iFolderPathService.selectFolderPathListWithoutPremission(folderPath);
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
     * 查询共享文件夹列表（is_shared=1 且 pid!=0）
     */
    @GetMapping("/shared/list")
    public AjaxResult listByIsShared() {
        return success(iFolderPathService.selectFolderPathListByIsShared());
    }
    /**
     * 修改文件夹共享状态（is_shared）
     */
    @Log(title = "修改文件夹共享状态", businessType = BusinessType.UPDATE)
//    @PreAuthorize("@ss.hasPermi('xcsc:folderPath:share')")
    @PutMapping("/shared")
    public AjaxResult updateShared(@RequestParam("id") Integer id,
                                   @RequestParam("isShared") Integer isShared) throws Exception {
        if (id == null) {
            return error("id不能为空");
        }
        if (isShared == null) {
            return error("isShared不能为空");
        }
        return toAjax(iFolderPathService.updateFolderIsShared(id, isShared));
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

    /**
     * 移动文件夹（将源文件夹移动到目标文件夹下）
     */
    @Log(title = "移动文件夹", businessType = BusinessType.UPDATE)
//    @PreAuthorize("@ss.hasPermi('xcsc:folderPath:move')")
    @PutMapping("/move")
    @Anonymous
    public AjaxResult moveFolder(@RequestParam("id") Integer id,
                                 @RequestParam("bizId") String bizId,
                                 @RequestParam("targetPid") String targetPid) throws Exception {
        return toAjax(iFolderPathService.moveFolder(id, bizId, targetPid));
    }
}
