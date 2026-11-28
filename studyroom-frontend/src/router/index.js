import { createRouter, createWebHistory } from 'vue-router'

import { setupRouterGuards } from './guards'
import { bindRouter } from '@/utils/navigation'

/**
 * 路由表：按端分组，各自挂载布局壳
 *   C 端  /         -> layouts/CLayout.vue     + views/c/*
 *   B 端  /admin    -> layouts/AdminLayout.vue + views/admin/*
 * 登录 / 改密为独立页面，不套布局。
 */
const routes = [
  /* ==================== C 端 ==================== */
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/c/Login.vue'),
    meta: { title: '登录', scope: 'c', guestOnly: true },
  },
  {
    path: '/',
    component: () => import('@/layouts/CLayout.vue'),
    children: [
      {
        path: '',
        name: 'home',
        alias: '/home',
        component: () => import('@/views/c/Home.vue'),
        meta: { title: '首页', scope: 'c' },
      },
      {
        path: 'rooms',
        name: 'rooms',
        component: () => import('@/views/c/RoomList.vue'),
        meta: { title: '自习室', scope: 'c' },
      },
      {
        path: 'rooms/:id',
        name: 'room-detail',
        component: () => import('@/views/c/RoomDetail.vue'),
        props: true,
        meta: { title: '自习室详情', scope: 'c' },
      },
      {
        path: 'reservation/my',
        redirect: { path: '/profile', query: { tab: 'reservation' } },
      },
      {
        path: 'announcements',
        name: 'announcements',
        component: () => import('@/views/c/AnnouncementList.vue'),
        meta: { title: '公告', scope: 'c' },
      },
      {
        path: 'announcements/:id(\\d+)',
        name: 'announcement-detail',
        component: () => import('@/views/c/AnnouncementDetail.vue'),
        props: true,
        meta: { title: '公告详情', scope: 'c' },
      },
      {
        path: 'news',
        name: 'news',
        component: () => import('@/views/c/NewsList.vue'),
        meta: { title: '资讯', scope: 'c' },
      },
      {
        path: 'news/:id(\\d+)',
        name: 'news-detail',
        component: () => import('@/views/c/NewsDetail.vue'),
        props: true,
        meta: { title: '资讯详情', scope: 'c' },
      },
      {
        path: 'community',
        name: 'community',
        alias: '/posts',
        component: () => import('@/views/c/Community.vue'),
        meta: { title: '交流论坛', scope: 'c' },
      },
      {
        path: 'community/new',
        name: 'post-create',
        alias: '/posts/new',
        component: () => import('@/views/c/PostCreate.vue'),
        meta: { title: '发布帖子', scope: 'c', requiresAuth: true },
      },
      {
        path: 'community/:id(\\d+)',
        name: 'post-detail',
        alias: '/posts/:id(\\d+)',
        component: () => import('@/views/c/PostDetail.vue'),
        props: true,
        meta: { title: '帖子详情', scope: 'c' },
      },
      {
        path: 'feedback',
        name: 'feedback',
        component: () => import('@/views/c/Feedback.vue'),
        meta: { title: '反馈中心', scope: 'c' },
      },
      {
        path: 'profile',
        name: 'profile',
        component: () => import('@/views/c/Profile.vue'),
        meta: { title: '个人中心', scope: 'c', requiresAuth: true },
      },
    ],
  },

  /* ==================== B 端 ==================== */
  {
    path: '/admin/login',
    name: 'admin-login',
    component: () => import('@/views/admin/Login.vue'),
    meta: { title: '管理员登录', scope: 'b', guestOnly: true },
  },
  {
    path: '/admin/change-password',
    name: 'admin-change-password',
    component: () => import('@/views/admin/ChangePassword.vue'),
    meta: {
      title: '修改密码',
      scope: 'b',
      requiresAuth: true,
      allowWhenPwdChangeRequired: true,
    },
  },
  {
    path: '/admin',
    component: () => import('@/layouts/AdminLayout.vue'),
    redirect: '/admin/dashboard',
    meta: { scope: 'b', requiresAuth: true },
    children: [
      {
        path: 'dashboard',
        name: 'admin-dashboard',
        component: () => import('@/views/admin/Dashboard.vue'),
        meta: { title: '数据看板' },
      },
      {
        path: 'rooms',
        name: 'admin-rooms',
        component: () => import('@/views/admin/RoomManage.vue'),
        meta: { title: '自习室管理' },
      },
      {
        path: 'rooms/:roomId/seats',
        name: 'admin-seats',
        component: () => import('@/views/admin/Seats.vue'),
        props: true,
        meta: { title: '座位管理' },
      },
      {
        path: 'reservations',
        name: 'admin-reservations',
        component: () => import('@/views/admin/ReservationManage.vue'),
        meta: { title: '预约管理' },
      },
      {
        path: 'users',
        name: 'admin-users',
        component: () => import('@/views/admin/Users.vue'),
        meta: { title: '用户管理' },
      },
      {
        path: 'admins',
        name: 'admin-admins',
        component: () => import('@/views/admin/Admins.vue'),
        meta: { title: '管理员管理' },
      },
      {
        path: 'categories',
        name: 'admin-categories',
        component: () => import('@/views/admin/Categories.vue'),
        meta: { title: '分类管理' },
      },
      {
        path: 'posts',
        name: 'admin-posts',
        component: () => import('@/views/admin/Posts.vue'),
        meta: { title: '帖子管理' },
      },
      {
        path: 'comments',
        name: 'admin-comments',
        component: () => import('@/views/admin/Comments.vue'),
        meta: { title: '评论管理' },
      },
      {
        path: 'feedbacks',
        name: 'admin-feedbacks',
        component: () => import('@/views/admin/Feedbacks.vue'),
        meta: { title: '反馈处理' },
      },
      {
        path: 'banners',
        name: 'admin-banners',
        component: () => import('@/views/admin/Banners.vue'),
        meta: { title: '轮播图管理' },
      },
      {
        path: 'announcements',
        name: 'admin-announcements',
        component: () => import('@/views/admin/Announcements.vue'),
        meta: { title: '公告管理' },
      },
      {
        path: 'news',
        name: 'admin-news',
        component: () => import('@/views/admin/News.vue'),
        meta: { title: '资讯管理' },
      },
      {
        path: 'audit-logs',
        name: 'admin-audit-logs',
        component: () => import('@/views/admin/AuditLogs.vue'),
        meta: { title: '审计日志' },
      },
    ],
  },

  /* ==================== 兜底 ==================== */
  {
    path: '/:pathMatch(.*)*',
    name: 'not-found',
    component: () => import('@/views/NotFound.vue'),
    meta: { title: '页面不存在' },
  },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
  scrollBehavior: () => ({ top: 0 }),
})

setupRouterGuards(router)
// 供拦截器做「清 token 后跳登录」的导航，避免 request.js 反向依赖 router 形成循环
bindRouter(router)

export default router
