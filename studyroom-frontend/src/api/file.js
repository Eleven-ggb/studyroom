/**
 * 文件上传（C31，双端唯一共用接口）
 * 路径相对 /api，见接口文档 2.9 / 4.5
 */
import request from './request'

/**
 * 上传图片（jpg/png，单文件 ≤5MB，后端同步生成缩略图）
 * 说明：不手动设置 Content-Type，交给 axios 依据 FormData 自动补 boundary。
 * @param {File|Blob} file 待上传文件
 * @returns {Promise<{ url:string, thumbnailUrl:string }>}
 */
export function uploadFile(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post('/files/upload', formData, {
    // 大文件上传放宽超时（默认 10s 对 5MB 图片可能不够）
    timeout: 30000,
  })
}

/**
 * 上传多张图片（顺序执行，避免并发触发后端限流）
 * @param {File[]} files
 * @returns {Promise<Array<{ url:string, thumbnailUrl:string }>>}
 */
export async function uploadFiles(files = []) {
  const results = []
  for (const file of files) {
    results.push(await uploadFile(file))
  }
  return results
}
