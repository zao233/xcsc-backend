package com.atcdi.xcsc.controller;

import com.atcdi.common.annotation.Log;
import com.atcdi.common.core.controller.BaseController;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.common.core.domain.model.LoginUser;
import com.atcdi.common.core.page.TableDataInfo;
import com.atcdi.common.enums.BusinessType;
import com.atcdi.common.utils.poi.ExcelUtil;
import com.atcdi.xcsc.domain.FileCollection;
import com.atcdi.xcsc.service.IFileCollectionService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 收藏Controller
 *
 * @author atcdi
 * @date 2025-09-26
 */
@RestController
@RequestMapping("/collection")
public class FileCollectionController extends BaseController
{
    @Autowired
    private IFileCollectionService fileCollectionService;

    /**
     * 查询收藏列表
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:fileCollection:list')")
    @GetMapping("/list")
    public AjaxResult list(FileCollection fileCollection)
    {
//        startPage();
        LoginUser loginUser = getLoginUser();
        fileCollection.setUserId(loginUser.getUserId());
        List<FileCollection> list = fileCollectionService.selectFileCollectionList(fileCollection);
        return success(list);
    }


    /**
     * 获取收藏详细信息
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:fileCollection:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id)
    {
        return success(fileCollectionService.selectFileCollectionById(id));
    }

    /**
     * 新增收藏
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:fileCollection:add')")
    @Log(title = "新增收藏", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody FileCollection fileCollection)
    {
        LoginUser loginUser = getLoginUser();
        fileCollection.setUserId(loginUser.getUserId());
        return toAjax(fileCollectionService.insertFileCollection(fileCollection));
    }

    /**
     * 修改收藏
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:fileCollection:edit')")
    @Log(title = "收藏", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody FileCollection fileCollection)
    {
        LoginUser loginUser = getLoginUser();
        fileCollection.setUserId(loginUser.getUserId());
        return toAjax(fileCollectionService.updateFileCollection(fileCollection));
    }

    /**
     * 删除收藏
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:fileCollection:remove')")
    @Log(title = "取消收藏", businessType = BusinessType.DELETE)
	@DeleteMapping("/del")
    public AjaxResult remove(@RequestParam Long fileId)
    {
        LoginUser loginUser = getLoginUser();
        Long userId = loginUser.getUserId();
        return toAjax(fileCollectionService.deleteFileCollection(userId,fileId));
    }
}
