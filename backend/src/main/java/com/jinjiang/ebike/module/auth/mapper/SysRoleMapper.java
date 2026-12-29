package com.jinjiang.ebike.module.auth.mapper;

import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.jinjiang.ebike.module.auth.entity.SysRole;

/**
 * Role queries needed by authentication, bootstrap and role management.
 */
@Mapper
public interface SysRoleMapper extends BaseMapper<SysRole> {

	@Select("""
			SELECT id, code, name, description, status, created_at, updated_at
			FROM sys_role
			WHERE code = #{code}
			LIMIT 1
			""")
	SysRole selectByCode(@Param("code") String code);

	@Select("SELECT permission_id FROM sys_role_permission WHERE role_id = #{roleId} ORDER BY permission_id")
	List<Long> selectPermissionIdsByRoleId(@Param("roleId") Long roleId);

	@Delete("DELETE FROM sys_role_permission WHERE role_id = #{roleId}")
	int deleteRolePermissions(@Param("roleId") Long roleId);

	@Insert("INSERT INTO sys_role_permission (role_id, permission_id) VALUES (#{roleId}, #{permissionId})")
	int insertRolePermission(@Param("roleId") Long roleId, @Param("permissionId") Long permissionId);

}
