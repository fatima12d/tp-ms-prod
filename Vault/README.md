# Vault (stockage persistant)

Les services client, commande et produit lisent les identifiants PostgreSQL
dans `secret/application`. Le mot de passe Redis est isolé dans
`secret/service-produit`. Chaque service utilise son propre rôle AppRole et
une policy en lecture seule.

## Préparation

1. Copier `.env.example` vers `.env` et renseigner les identifiants utilisés
   pour PostgreSQL, Redis et les rôles AppRole. Générer des valeurs aléatoires
   distinctes pour chaque `*_VAULT_ROLE_ID` et `*_VAULT_SECRET_ID`. Ne jamais
   ajouter `.env` au dépôt.
2. Démarrer uniquement Vault :

   ```powershell
   docker compose up -d vault
   ```

3. Initialiser Vault une seule fois et conserver les clés d’unseal ainsi que le
   token initial dans un gestionnaire de secrets, hors du dépôt :

   ```powershell
   docker compose exec vault vault operator init
   ```

4. Déverrouiller Vault avec trois des clés générées :

   ```powershell
   docker compose exec vault vault operator unseal
   ```

   Répéter la commande avec deux autres clés. Après un redémarrage du serveur,
   il faudra le déverrouiller de nouveau.

5. Fournir temporairement le token opérateur dans l’environnement PowerShell,
   puis charger les policies, secrets et rôles AppRole :

   ```powershell
   $secureToken = Read-Host "Token opérateur Vault" -AsSecureString
   $env:VAULT_TOKEN = [System.Net.NetworkCredential]::new("", $secureToken).Password
   docker compose --profile vault-setup run --rm -e VAULT_TOKEN vault-bootstrap
   Remove-Item Env:\VAULT_TOKEN
   Remove-Variable secureToken
   ```

   Ne pas enregistrer le token opérateur dans `.env` ni dans les fichiers du
   dépôt.

6. Démarrer les services applicatifs :

   ```powershell
   docker compose up -d
   ```

Le volume `vault-data` conserve les données chiffrées de Vault. Les valeurs
AppRole doivent être fournies localement dans `.env`; elles ne sont pas
commitées par le dépôt. Pour les faire tourner, mettre à jour `.env`, puis
relancer `vault-bootstrap` : les anciens Secret IDs AppRole sont révoqués
avant la création des nouveaux.

Cette configuration HTTP, avec TLS désactivé, est destinée à un environnement
local uniquement. Une installation exposée ou de production doit utiliser TLS,
une gestion sécurisée du déverrouillage et un stockage adapté à la haute
disponibilité.
