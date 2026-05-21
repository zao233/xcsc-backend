package com.atcdi.xcsc.mapper;

import java.util.List;
import com.atcdi.xcsc.domain.Material;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 素材Mapper接口
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Mapper
public interface MaterialMapper
{
    /**
     * 查询素材
     *
     * @param materialId 素材主键
     * @return 素材
     */
    public Material selectMaterialByMaterialId(Long materialId);

    public List<Material> selectMaterialByMaterialIds(@Param("materialIds") List<Long> materialIds);

    /**
     * 查询素材列表
     *
     * @param material 素材
     * @return 素材集合
     */
    public List<Material> selectMaterialList(Material material);

    /**
     * 新增素材
     *
     * @param material 素材
     * @return 结果
     */
    public int insertMaterial(Material material);

    /**
     * 修改素材
     *
     * @param material 素材
     * @return 结果
     */
    public int updateMaterial(Material material);

    /**
     * 删除素材
     *
     * @param materialId 素材主键
     * @return 结果
     */
    public int deleteMaterialByMaterialId(Long materialId);

    /**
     * 批量删除素材
     *
     * @param materialIds 需要删除的数据主键集合
     * @return 结果
     */
    public int deleteMaterialByMaterialIds(Long[] materialIds);
}
