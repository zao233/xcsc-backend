package com.atcdi.xcsc.controller;

import java.util.List;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.atcdi.common.annotation.Log;
import com.atcdi.common.core.controller.BaseController;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.common.enums.BusinessType;
import com.atcdi.xcsc.domain.Section;
import com.atcdi.xcsc.service.ISectionService;
import com.atcdi.common.utils.poi.ExcelUtil;
import com.atcdi.common.core.page.TableDataInfo;

/**
 * 板块Controller
 *
 * @author atcdi
 * @date 2025-09-26
 */
@RestController
@RequestMapping("/xcsc/section")
public class SectionController extends BaseController
{
    @Autowired
    private ISectionService sectionService;

    /**
     * 查询板块列表
     */
    @PreAuthorize("@ss.hasPermi('xcsc:section:list')")
    @GetMapping("/list")
    public TableDataInfo list(Section section)
    {
        startPage();
        List<Section> list = sectionService.selectSectionList(section);
        return getDataTable(list);
    }

    /**
     * 导出板块列表
     */
    @PreAuthorize("@ss.hasPermi('xcsc:section:export')")
    @Log(title = "板块", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, Section section)
    {
        List<Section> list = sectionService.selectSectionList(section);
        ExcelUtil<Section> util = new ExcelUtil<Section>(Section.class);
        util.exportExcel(response, list, "板块数据");
    }

    /**
     * 获取板块详细信息
     */
    @PreAuthorize("@ss.hasPermi('xcsc:section:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id)
    {
        return success(sectionService.selectSectionById(id));
    }

    /**
     * 新增板块
     */
    @PreAuthorize("@ss.hasPermi('xcsc:section:add')")
    @Log(title = "板块", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody Section section)
    {
        return toAjax(sectionService.insertSection(section));
    }

    /**
     * 修改板块
     */
    @PreAuthorize("@ss.hasPermi('xcsc:section:edit')")
    @Log(title = "板块", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody Section section)
    {
        return toAjax(sectionService.updateSection(section));
    }

    /**
     * 删除板块
     */
    @PreAuthorize("@ss.hasPermi('xcsc:section:remove')")
    @Log(title = "板块", businessType = BusinessType.DELETE)
	@DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        return toAjax(sectionService.deleteSectionByIds(ids));
    }
}
