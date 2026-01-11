package com.atcdi.xcsc.controller;

import com.atcdi.common.annotation.Log;
import com.atcdi.common.core.controller.BaseController;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.common.core.domain.entity.SysDept;
import com.atcdi.common.enums.BusinessType;

import com.atcdi.system.service.ISysDeptService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 部门Controller
 * 
 * @author atcdi
 * @date 2026-01-09
 */
@RestController
@RequestMapping("/dept")
public class DeptController extends BaseController {

    @Autowired
    private ISysDeptService deptService;

    /**
     * 查询部门列表（可用于板块分类）
     */
    @GetMapping("/listAll")
    public AjaxResult listAll() {
        List<SysDept> list = deptService.selectDeptList(new SysDept()); // 查询所有部门
        return success(list);
    }

    /**
     * 查询部门详细信息
     */
    @GetMapping("/{deptId}")
    public AjaxResult getInfo(@PathVariable("deptId") Long deptId) {
        return success(deptService.selectDeptById(deptId));
    }

    /**
     * 新增部门
     */
    @Log(title = "部门管理", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody SysDept sysDept) {
        return toAjax(deptService.insertDept(sysDept));
    }

    /**
     * 修改部门
     */
    @Log(title = "部门管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody SysDept sysDept) {
        return toAjax(deptService.updateDept(sysDept));
    }

    /**
     * 删除部门
     */
    @Log(title = "部门管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/del")
    public AjaxResult remove(@RequestParam Long deptId) {
        return toAjax(deptService.deleteDeptById(deptId));
    }
}
