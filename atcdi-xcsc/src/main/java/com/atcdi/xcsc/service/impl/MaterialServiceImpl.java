package com.atcdi.xcsc.service.impl;

import java.util.List;
import com.atcdi.common.utils.DateUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.atcdi.xcsc.mapper.MaterialMapper;
import com.atcdi.xcsc.domain.Material;
import com.atcdi.xcsc.service.IMaterialService;

/**
 * 素材Service业务层处理
 * 
 * @author atcdi
 * @date 2025-09-26
 */
@Service
public class MaterialServiceImpl implements IMaterialService 
{
    @Autowired
    private MaterialMapper materialMapper;

    /**
     * 查询素材
     * 
     * @param materialId 素材主键
     * @return 素材
     */
    @Override
    public Material selectMaterialByMaterialId(Long materialId)
    {
        return materialMapper.selectMaterialByMaterialId(materialId);
    }

    /**
     * 查询素材列表
     * 
     * @param material 素材
     * @return 素材
     */
    @Override
    public List<Material> selectMaterialList(Material material)
    {
        return materialMapper.selectMaterialList(material);
    }

    /**
     * 新增素材
     * 
     * @param material 素材
     * @return 结果
     */
    @Override
    public int insertMaterial(Material material)
    {
        material.setCreateTime(DateUtils.getNowDate());
        return materialMapper.insertMaterial(material);
    }

    /**
     * 修改素材
     * 
     * @param material 素材
     * @return 结果
     */
    @Override
    public int updateMaterial(Material material)
    {
        material.setUpdateTime(DateUtils.getNowDate());
        return materialMapper.updateMaterial(material);
    }

    /**
     * 批量删除素材
     * 
     * @param materialIds 需要删除的素材主键
     * @return 结果
     */
    @Override
    public int deleteMaterialByMaterialIds(Long[] materialIds)
    {
        return materialMapper.deleteMaterialByMaterialIds(materialIds);
    }

    /**
     * 删除素材信息
     * 
     * @param materialId 素材主键
     * @return 结果
     */
    @Override
    public int deleteMaterialByMaterialId(Long materialId)
    {
        return materialMapper.deleteMaterialByMaterialId(materialId);
    }
}
