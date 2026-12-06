import api from './client'

function apiMessage(erro, fallback) {
  const data = erro?.response?.data
  if (typeof data?.message === 'string' && data.message.trim()) return data.message
  if (typeof data === 'string' && data.trim()) return data
  return fallback
}

function montarFormData(file, idContaBancaria) {
  const form = new FormData()
  form.append('arquivo', file, file.name)
  if (idContaBancaria) form.append('idContaBancaria', String(idContaBancaria))
  return form
}

export async function previsualizarExtratoOfx(file, idContaBancaria) {
  try {
    const resposta = await api.post('/extratos/previa', montarFormData(file, idContaBancaria))
    return resposta.data
  } catch (erro) {
    throw new Error(apiMessage(erro, 'Não foi possível ler o arquivo OFX no servidor.'))
  }
}

export async function importarExtratoOfx(file, idContaBancaria) {
  try {
    const resposta = await api.post('/extratos/importar', montarFormData(file, idContaBancaria))
    return resposta.data
  } catch (erro) {
    throw new Error(apiMessage(erro, 'Não foi possível importar o arquivo OFX.'))
  }
}
