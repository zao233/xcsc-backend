package com.atcdi.xcsc.service.impl;

import com.atcdi.common.utils.DateUtils;
import com.atcdi.common.utils.StringUtils;
import com.atcdi.common.utils.uuid.IdUtils;
import com.atcdi.xcsc.domain.FolderPath;
import com.atcdi.xcsc.mapper.FolderPathMapper;
import com.atcdi.xcsc.service.IFolderPathService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.Date;
import java.util.List;

/**
 * 板块Service业务层处理
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Service
public class FolderPathServiceImpl implements IFolderPathService {
    @Autowired
    private FolderPathMapper folderPathMapper;

    /**
     * 查询板块
     *
     * @param id 板块主键
     * @return 板块
     */
    @Override
    public FolderPath selectFolderPathById(Long id) {
        return folderPathMapper.selectFolderPathById(id);
    }

    /**
     * 查询板块列表
     *
     * @param folderPath 板块
     * @return 板块
     */
    @Override
    public List<FolderPath> selectFolderPathList(FolderPath folderPath) {
        return folderPathMapper.selectFolderPathList(folderPath);
    }

    /**
     * 新增板块
     *
     * @param folderPath 板块
     * @return 结果
     */
    @Override
    public int insertFolderPath(FolderPath folderPath) {
//        判断动态目录，如果已存在父级，就挂目录
        String filePath = folderPath.getFilePath();
        if (StringUtils.isBlank(filePath)) {
            throw new RuntimeException("文件路径不能为空！");
        }
        String uuid = IdUtils.simpleUUID();
        folderPath.setBizId(uuid);
        folderPath.setCreateTime(DateUtils.getNowDate());
        return folderPathMapper.insertFolderPath(folderPath);
    }

    /**
     * 修改板块
     *
     * @param folderPath 板块
     * @return 结果
     */
    @Override
    public int updateFolderPath(FolderPath folderPath) {
        folderPath.setUpdateTime(DateUtils.getNowDate());
        return folderPathMapper.updateFolderPath(folderPath);
    }

    /**
     * 批量删除板块
     *
     * @param ids 需要删除的板块主键
     * @return 结果
     */
    @Override
    public int deleteFolderPathByIds(Long[] ids) {
        return folderPathMapper.deleteFolderPathByIds(ids);
    }

    /**
     * 删除板块信息
     *
     * @param id 板块主键
     * @return 结果
     */
    @Override
    public int deleteFolderPathById(Long id) {
        return folderPathMapper.deleteFolderPathById(id);
    }
}
