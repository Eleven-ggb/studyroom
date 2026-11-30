package com.eleven.studyroom.service.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eleven.studyroom.entity.User;
import com.eleven.studyroom.mapper.UserMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 作者名回填 —— 把 VO 里的 {@code authorId} 补成可读的账号名。
 *
 * <p><b>为什么要单独抽一个组件：</b>帖子、评论的 VO 都只存 {@code author_id}
 * （内容表不该冗余用户名字段，改名时会全表不一致）。但审核后台看到的是一列
 * {@code 141 / 138}，管理员得去用户管理页反查才知道是谁 —— 这个信息缺口必须补上。</p>
 *
 * <p><b>为什么不用「逐条查用户」：</b>一页 10 条帖子就是 10 次
 * {@code SELECT ... FROM user WHERE id = ?}，N+1 在分页列表上是线性放大的。
 * 这里按页收集 authorId、去重后一次 {@code IN} 查询，固定 1 次往返。</p>
 *
 * <p><b>为什么取 {@code username} 而不是 {@code name}：</b>后台是核对视角，
 * 要的是一眼能和用户管理列表对上的唯一键；昵称可以重名、可以随时改，
 * 反而增加辨认成本。C 端若要展示昵称，自行取 {@code name} 即可，互不影响。</p>
 *
 * <p>返回 Map 而非抛异常：作者已被封禁或数据被手工清理时，查不到就留空，
 * 由前端回落显示 ID —— 名字补不上是次要问题，不能因此让列表接口 500。</p>
 */
@Component
public class UserNameResolver {

    @Autowired
    private UserMapper userMapper;

    /**
     * 批量解析 userId → username。
     *
     * @param userIds 可含 null、可重复（内部会过滤与去重）
     * @return 查到的映射；入参为空或全部为 null 时返回空 Map
     */
    public Map<Long, String> resolve(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        // LinkedHashSet：去重的同时保持首次出现顺序，IN 列表的顺序对结果无影响，
        // 但稳定顺序让 SQL 日志可复现，排查问题时省心
        Set<Long> ids = userIds.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (ids.isEmpty()) {
            return Map.of();
        }

        // 只 select 两列：user 表有 password 哈希，全列查出来再丢弃毫无必要
        List<User> users = userMapper.selectList(new LambdaQueryWrapper<User>()
                .select(User::getId, User::getUsername)
                .in(User::getId, ids));

        return users.stream()
                .filter(u -> u.getUsername() != null)
                .collect(Collectors.toMap(User::getId, User::getUsername, (a, b) -> a));
    }

    /**
     * 就地回填一页 VO 的作者名。
     *
     * <p>用 {@code Function} / {@code BiConsumer} 而不是给 PostVO、CommentVO 抽公共接口：
     * VO 是契约产物，为了复用一段装配逻辑去改它的类型层次不划算，
     * 传两个方法引用即可，调用处一眼能看出「从哪个字段读、往哪个字段写」。</p>
     *
     * @param rows     待回填的 VO 列表（原地修改）
     * @param idGetter 取 authorId 的方法引用，如 {@code PostVO::getAuthorId}
     * @param setter   写 authorName 的方法引用，如 {@code PostVO::setAuthorName}
     */
    public <T> void fillAuthorNames(List<T> rows,
                                    Function<T, Long> idGetter,
                                    BiConsumer<T, String> setter) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Map<Long, String> names = resolve(rows.stream().map(idGetter).toList());
        for (T row : rows) {
            setter.accept(row, names.get(idGetter.apply(row)));
        }
    }

    /**
     * 反向解析 —— 管理员在筛选框里输入的内容 → 用户 ID 集合。
     *
     * <p><b>为什么必须支持账号名：</b>列表里作者列显示的是 {@code uifit01}，
     * 但筛选框只收数字 ID 的时候，管理员唯一的办法是去用户管理页反查 ID 再回来粘贴。
     * 「看得见什么就能拿什么去筛」是列表筛选的基本要求。</p>
     *
     * <p>解析优先级：</p>
     * <ol>
     *   <li>空白 → {@link AuthorFilter#NONE}，不筛选</li>
     *   <li>纯数字（可带 {@code #} 前缀，允许管理员直接粘列表里的展示值）→ 按 ID 精确</li>
     *   <li>账号名精确命中 → 只取这一条</li>
     *   <li>否则按账号名模糊匹配，取全部命中</li>
     * </ol>
     *
     * <p><b>为什么精确优先而不是直接模糊：</b>库里有 {@code stu} 与 {@code stu001 / stu002} 时，
     * 输入全名 {@code stu} 却把同前缀的账号全都带出来，反而盖住了真正想看的那一条。
     * 精确命中就收敛到一条，没命中再放宽 —— 这是「由窄到宽」的自然顺序。</p>
     *
     * @param raw 筛选框原始输入，可为 null
     * @return 三态解析结果，见 {@link AuthorFilter}
     */
    public AuthorFilter resolveAuthorIds(String raw) {
        String keyword = raw == null ? "" : raw.trim();
        if (!keyword.isEmpty() && keyword.charAt(0) == '#') {
            keyword = keyword.substring(1).trim();
        }
        if (keyword.isEmpty()) {
            return AuthorFilter.NONE;
        }

        // 长度设上限：parseLong 溢出会抛 NumberFormatException；
        // 而超长纯数字本来也不可能是 ID，按账号名去查更安全
        if (keyword.length() <= 18 && keyword.chars().allMatch(Character::isDigit)) {
            return new AuthorFilter(true, List.of(Long.parseLong(keyword)));
        }

        List<Long> exact = selectIdsByUsername(keyword, false);
        if (!exact.isEmpty()) {
            return new AuthorFilter(true, exact);
        }
        return new AuthorFilter(true, selectIdsByUsername(keyword, true));
    }

    /** 按账号名查 ID：{@code fuzzy=false} 为等值，{@code true} 为 LIKE */
    private List<Long> selectIdsByUsername(String keyword, boolean fuzzy) {
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<User>()
                .select(User::getId);
        if (fuzzy) {
            wrapper.like(User::getUsername, keyword);
        } else {
            wrapper.eq(User::getUsername, keyword);
        }
        return userMapper.selectList(wrapper).stream().map(User::getId).toList();
    }
}
