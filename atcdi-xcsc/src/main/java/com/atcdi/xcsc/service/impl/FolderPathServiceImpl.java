package com.atcdi.xcsc.service.impl;

import com.atcdi.common.utils.DateUtils;
import com.atcdi.common.utils.StringUtils;
import com.atcdi.common.utils.uuid.IdUtils;
import com.atcdi.xcsc.domain.FolderPath;
import com.atcdi.xcsc.mapper.FilePathMappingMapper;
import com.atcdi.xcsc.mapper.FolderPathMapper;
import com.atcdi.xcsc.service.IFolderPathService;
import com.atcdi.xcsc.service.ISysFileService;
import com.atcdi.xcsc.util.MinioConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * 文件夹Service业务层处理
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Service
public class FolderPathServiceImpl implements IFolderPathService {
    @Autowired
    private FolderPathMapper folderPathMapper;
    @Autowired
    private FilePathMappingMapper filePathMappingMapper;
    @Autowired
    private ISysFileService iSysFileService;

    /**
     * 查询文件夹
     *
     * @param id 文件夹主键
     * @return 文件夹
     */
    @Override
    public FolderPath selectFolderPathById(Long id) {
        return folderPathMapper.selectFolderPathById(id);
    }

    /**
     * 查询文件夹列表
     *
     * @param folderPath 文件夹
     * @return 文件夹
     */
    @Override
    public List<FolderPath> selectFolderPathList(FolderPath folderPath) {
        return folderPathMapper.selectFolderPathList(folderPath);
    }

    /**
     * 新增文件夹
     *
     * @param folderPath 文件夹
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
     * 修改文件夹
     *
     * @param folderPath 文件夹
     * @return 结果
     */
    @Override
    public int updateFolderPath(FolderPath folderPath) {
        folderPath.setUpdateTime(DateUtils.getNowDate());
        return folderPathMapper.updateFolderPath(folderPath);
    }

    /**
     * 批量删除文件夹
     *
     * @param bizIds 需要删除的文件夹主键
     * @return 结果
     */
    @Override
    @Transactional
    public int deleteFolderPathByBizIds(String[] bizIds) {
        List<String> removePath = filePathMappingMapper.selectMinioPathMappingByFolderIds(bizIds);
        iSysFileService.removeObjects(removePath);
        filePathMappingMapper.deleteFilePathMappingByFolderIds(bizIds);
        return folderPathMapper.deleteFolderPathByIds(bizIds);
    }

    /**
     * 删除文件夹信息
     *
     * @param id 文件夹主键
     * @return 结果
     */
    @Override
    public int deleteFolderPathById(Long id) {
        return folderPathMapper.deleteFolderPathById(id);
    }
}
