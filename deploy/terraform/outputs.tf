output "server_ipv4" {
  description = "Public IPv4 address of the GhostKey relay VPS (SSH administration only)"
  value       = hcloud_server.relay.ipv4_address
}

output "ssh_command" {
  description = "SSH command to connect to the provisioned host"
  value       = "ssh root@${hcloud_server.relay.ipv4_address}"
}

output "qr_logs_command" {
  description = "Command to display the .onion URL and scannable terminal QR code"
  value       = "ssh root@${hcloud_server.relay.ipv4_address} 'docker logs ghostkey-relay'"
}
