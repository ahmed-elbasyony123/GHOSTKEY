terraform {
  required_version = ">= 1.5.0"

  required_providers {
    hcloud = {
      source  = "hetznercloud/hcloud"
      version = "~> 1.49"
    }
  }
}

provider "hcloud" {
  token = var.hcloud_token
}

resource "hcloud_ssh_key" "operator" {
  name       = "${var.server_name}-operator"
  public_key = var.ssh_public_key
}

# Zero clearnet relay ports exposed: Tor v3 Hidden Services make outbound connections only.
resource "hcloud_firewall" "ssh_only" {
  name = "${var.server_name}-ssh-only"

  rule {
    description = "Allow SSH administration only"
    direction   = "in"
    protocol    = "tcp"
    port        = "22"
    source_ips  = var.ssh_allowed_cidrs
  }
}

resource "hcloud_server" "relay" {
  name         = var.server_name
  server_type  = var.server_type
  image        = var.image
  location     = var.location
  ssh_keys     = [hcloud_ssh_key.operator.id]
  firewall_ids = [hcloud_firewall.ssh_only.id]
  user_data    = file("${path.module}/../cloud-init/ghostkey-relay.yaml")
}
