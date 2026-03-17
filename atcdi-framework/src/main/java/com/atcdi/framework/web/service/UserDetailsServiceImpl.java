package com.atcdi.framework.web.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import com.atcdi.common.core.domain.entity.SysUser;
import com.atcdi.common.core.domain.model.LoginUser;
import com.atcdi.common.enums.UserStatus;
import com.atcdi.common.exception.ServiceException;
import com.atcdi.common.utils.StringUtils;
import com.atcdi.system.service.ISysUserService;

/**
 * 用户验证处理
 *
 * @author atcdi
 */
@Service
public class UserDetailsServiceImpl implements UserDetailsService
{
    private static final Logger log = LoggerFactory.getLogger(UserDetailsServiceImpl.class);

    /**
     * 为了避免“用户名不存在”与“密码错误”提示差异导致账号枚举风险，
     * 这里统一对外抛出 UsernameNotFoundException（Spring Security 会将其当作 BadCredentials 处理）。
     */
    private static final String LOGIN_FAIL_MASK_MESSAGE = "用户名不存在/密码错误";

    @Autowired
    private ISysUserService userService;
    
    @Autowired
    private SysPasswordService passwordService;

    @Autowired
    private SysPermissionService permissionService;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException
    {
        SysUser user = userService.selectUserByUserName(username);
        if (StringUtils.isNull(user))
        {
            log.info("登录用户：{} 不存在.", username);
            // 统一提示：不暴露具体是“用户不存在”还是“密码错误”
            throw new ServiceException(LOGIN_FAIL_MASK_MESSAGE);
        }
        else if (UserStatus.DELETED.getCode().equals(user.getDelFlag()))
        {
            log.info("登录用户：{} 已被删除.", username);
            // 保持原有禁用/删除账号提示（如也需要隐藏，可同样改为 UsernameNotFoundException）
            throw new ServiceException("对不起，您的账号：" + username + " 已被删除");
        }
        else if (UserStatus.DISABLE.getCode().equals(user.getStatus()))
        {
            log.info("登录用户：{} 已被停用.", username);
            throw new ServiceException("对不起，您的账号：" + username + " 已停用");
        }

        passwordService.validate(user);

        return createLoginUser(user);
    }

    public UserDetails createLoginUser(SysUser user)
    {
        return new LoginUser(user.getUserId(), user.getDeptId(), user, permissionService.getMenuPermission(user));
    }
}
