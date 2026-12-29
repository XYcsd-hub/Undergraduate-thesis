package com.jinjiang.ebike.module.auth.mapper;

import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.jinjiang.ebike.module.auth.entity.SysRole;
import com.jinjiang.ebike.module.auth.entity.SysUser;

/**
 * User and RBAC queries needed by authentication.
 */
@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {

	@Select("""
			SELECT id, username, password_hash, display_name, status, last_login_at, created_at, updated_at
			FROM sys_user
			WHERE username = #{username}
			LIMIT 1
			""")
	SysUser selectByUsername(@Param("username") String username);

	@Select("""
			SELECT r.id, r.code, r.name, r.description, r.status, r.created_at, r.updated_at
			FROM sys_role r
			INNER JOIN sys_user_role ur ON ur.role_id = r.id
			WHERE ur.user_id = #{userId} AND r.status = 1
			ORDER BY r.id
			""")
	List<SysRole> selectRolesByUserId(@Param("userId") Long userId);

	@Select("""
			SELECT DISTINCT p.code
			FROM sys_permission p
			INNER JOIN sys_role_permission rp ON rp.permission_id = p.id
			INNER JOIN sys_role r ON r.id = rp.role_id
			INNER JOIN sys_user_role ur ON ur.role_id = r.id
			WHERE ur.user_id = #{userId} AND r.status = 1 AND p.status = 1
			ORDER BY p.code
			""")
	List<String> selectPermissionCodesByUserId(@Param("userId") Long userId);

	@Insert("INSERT INTO sys_user_role (user_id, role_id) VALUES (#{userId}, #{roleId})")
	int insertUserRole(@Param("userId") Long userId, @Param("roleId") Long roleId);

	@Delete("DELETE FROM sys_user_role WHERE user_id = #{userId}")
	int deleteUserRoles(@Param("userId") Long userId);

	@Select("""
			SELECT DISTINCT ur.user_id
			FROM sys_user_role ur
			INNER JOIN sys_role r ON r.id = ur.role_id
			WHERE r.code = #{roleCode} AND r.status = 1
			""")
	List<Long> selectUserIdsByRoleCode(@Param("roleCode") String roleCode);

}
