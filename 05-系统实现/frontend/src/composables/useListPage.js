import { ref } from 'vue'
import { describeError } from '../api/errors'

/**
 * 列表页公共分页与消息状态（page / total / totalPages / loading / errorText / errorCode / requestId / actionText）。
 */
export function useListPage(initialSize = 10) {
  const items = ref([])
  const total = ref(0)
  const totalPages = ref(0)
  const page = ref(1)
  const size = initialSize
  const loading = ref(false)
  const errorText = ref('')
  const errorCode = ref('')
  const requestId = ref('')
  const actionText = ref('')

  function clearMessages(withAction = false) {
    errorText.value = ''
    errorCode.value = ''
    requestId.value = ''
    if (withAction) actionText.value = ''
  }

  function fail(error) {
    const info = describeError(error)
    errorText.value = info.message
    errorCode.value = info.code
    requestId.value = info.requestId
    return info
  }

  function applyPage(data, fallbackPage = 1) {
    items.value = (data && data.items) || []
    total.value = (data && data.total) ?? 0
    totalPages.value = (data && data.totalPages) ?? 0
    page.value = (data && data.page) ?? fallbackPage
  }

  function clearRows() {
    items.value = []
    total.value = 0
    totalPages.value = 0
  }

  return {
    items,
    total,
    totalPages,
    page,
    size,
    loading,
    errorText,
    errorCode,
    requestId,
    actionText,
    clearMessages,
    fail,
    applyPage,
    clearRows,
  }
}
