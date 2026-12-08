variable "hcloud_token" {
  description = "Hetzner Cloud API token"
  type        = string
  sensitive   = true
}

variable "server_name" {
  description = "Hostname for the GhostKey Blind Relay VPS"
  type        = string
  default     = "ghostkey-relay"
}

variable "server_type" {
  description = "Hetzner Cloud server type (2 vCPU / 2-4 GB RAM recommended)"
  type        = string
  default     = "cx22"
}

variable "location" {
  description = "Hetzner datacenter location (e.g. fsn1, nbg1, hel1, ash, hil)"
  type        = string
  default     = "fsn1"
}

variable "image" {
  description = "Base OS image for Cloud-Init provisioning"
  type        = string
  default     = "ubuntu-24.04"
}

variable "ssh_public_key" {
  description = "SSH public key material used for administrative access"
  type        = string
}

variable "ssh_allowed_cidrs" {
  description = "CIDR blocks permitted to reach SSH (port 22), e.g. [\"YOUR.PUBLIC.IP/32\"]. All other inbound ports remain blocked."
  type        = list(string)

  validation {
    condition     = length(var.ssh_allowed_cidrs) > 0
    error_message = "Specify at least one CIDR block in ssh_allowed_cidrs (do not leave SSH open without explicit operator intent)."
  }
}
