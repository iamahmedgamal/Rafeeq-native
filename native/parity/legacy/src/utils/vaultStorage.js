import { VAULT_DB_NAME } from './vaultCrypto.js'

export const VAULT_DOCUMENTS = 'docs'
export const VAULT_KEYS = 'keys'

export function openVaultDatabase() {
  return new Promise((resolve, reject) => {
    // V2 was also opened by quick actions without creating the stores.
    const request = indexedDB.open(VAULT_DB_NAME, 3)
    request.onupgradeneeded = () => {
      const db = request.result
      if (!db.objectStoreNames.contains(VAULT_DOCUMENTS)) db.createObjectStore(VAULT_DOCUMENTS, { keyPath:'id' })
      if (!db.objectStoreNames.contains(VAULT_KEYS)) db.createObjectStore(VAULT_KEYS, { keyPath:'id' })
    }
    request.onsuccess = () => {
      const db = request.result
      db.onversionchange = () => db.close()
      resolve(db)
    }
    request.onerror = () => reject(request.error)
  })
}

export async function vaultTransaction(store, mode, operation) {
  const db=await openVaultDatabase()
  try {
    return await new Promise((resolve, reject) => {
      const transaction=db.transaction(store,mode)
      const request=operation(transaction.objectStore(store))
      transaction.oncomplete=()=>resolve(request?.result)
      transaction.onabort=()=>reject(transaction.error||new Error('Vault operation canceled'))
      transaction.onerror=()=>reject(transaction.error)
    })
  } finally { db.close() }
}
